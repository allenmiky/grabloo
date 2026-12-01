package ir.amirab.downloader.downloaditem.torrent

import ir.amirab.downloader.DownloadManager
import ir.amirab.downloader.destination.DestWriter
import ir.amirab.downloader.destination.DownloadDestination
import ir.amirab.downloader.downloaditem.DownloadJob
import ir.amirab.downloader.downloaditem.DownloadJobExtraConfig
import ir.amirab.downloader.downloaditem.DownloadJobStatus
import ir.amirab.downloader.downloaditem.DownloadStatus
import ir.amirab.downloader.downloaditem.IDownloadItem
import ir.amirab.downloader.exception.TooManyErrorException
import ir.amirab.downloader.part.DownloadPart
import ir.amirab.downloader.part.PartDownloadStatus
import ir.amirab.downloader.utils.ExceptionUtils
import ir.amirab.util.tryLocked
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.libtorrent4j.AnnounceEntry
import org.libtorrent4j.Priority
import org.libtorrent4j.Sha1Hash
import org.libtorrent4j.TorrentFlags
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentInfo
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

class TorrentDownloadDestination(
    outputFile: File,
) : DownloadDestination(outputFile = outputFile) {
    override fun getWriterFor(part: DownloadPart): DestWriter {
        error("TorrentDownloadDestination does not use part writers")
    }

    override fun canGetFileWriter(): Boolean = false

    override suspend fun prepareFile(onProgressUpdate: (Int?) -> Unit) {
        outputFile.parentFile?.mkdirs()
    }

    override fun flush() {}

    override fun onAllPartsCompleted(onProgressUpdate: (Int?) -> Unit) {
        // libtorrent4j writes torrent files directly to the target folder
    }

    override suspend fun isDownloadedPartsIsValid(): Boolean = outputFile.exists()

    override fun deleteOutputFile() {
        if (outputFile.isDirectory) {
            outputFile.deleteRecursively()
        } else {
            outputFile.delete()
        }
    }
}

data class TorrentChunkProgress(
    val index: Int,
    val downloadedBytes: Long,
    val lengthBytes: Long,
    val percent: Int,
    val status: PartDownloadStatus,
)

data class TorrentProgressSnapshot(
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val downloadSpeed: Long = 0L,
    val uploadSpeed: Long = 0L,
    val totalUploaded: Long = 0L,
    val peers: Int = 0,
    val seeds: Int = 0,
    val isSeeding: Boolean = false,
    val ratio: Float = 0f,
    val statusText: String? = null,
    val chunks: List<TorrentChunkProgress> = emptyList(),
)

class TorrentDownloadJob(
    override val downloadItem: TorrentDownloadItem,
    downloadManager: DownloadManager,
    private val sessionHolder: TorrentSessionHolder,
) : DownloadJob(downloadManager = downloadManager) {

    private lateinit var destination: TorrentDownloadDestination

    private val _progressFlow = MutableStateFlow(
        TorrentProgressSnapshot(
            downloadedBytes = 0L,
            totalBytes = downloadItem.contentLength,
            totalUploaded = downloadItem.totalUploaded,
        ),
    )
    val progressFlow = _progressFlow.asStateFlow()

    @Volatile
    private var torrentHandle: TorrentHandle? = null

    @Volatile
    private var isBooted = false

    private val controlMutex = Mutex()
    private var monitorJob: Job? = null

    private fun jobDataDir(): File =
        downloadManager.downloadDataFolder.resolve("torrent_${id}")

    private fun resumeFile(): File =
        jobDataDir().resolve("fastresume.dat")

    private fun cachedTorrentFile(): File =
        jobDataDir().resolve("metadata.torrent")

    override fun getDestination(): DownloadDestination = destination

    override suspend fun actualBoot() {
        initializeDestination()
        isBooted = true
    }

    override fun initializeDestination() {
        val outFile = downloadManager.calculateOutputFile(downloadItem)
        destination = TorrentDownloadDestination(outFile)
    }

    override suspend fun reset() {
        pause()
        torrentHandle?.let { handle ->
            runCatching {
                sessionHolder.ensureStarted().remove(handle)
            }
            sessionHolder.unregisterHandle(handle)
            torrentHandle = null
        }
        jobDataDir().deleteRecursively()
        downloadItem.status = DownloadStatus.Added
        downloadItem.totalUploaded = 0L
        _progressFlow.value = TorrentProgressSnapshot(
            downloadedBytes = 0L,
            totalBytes = downloadItem.contentLength,
        )
        _status.value = DownloadJobStatus.IDLE
        saveState()
    }

    override suspend fun resume() {
        controlMutex.tryLocked {
            if (_isDownloadActive.value) return@tryLocked
            if (!isBooted) boot()
            _isDownloadActive.value = true
            onDownloadResuming()

            val jobScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            activeDownloadScope = jobScope

            monitorJob = jobScope.launch {
                try {
                    runTorrentSession()
                } catch (e: CancellationException) {
                    onDownloadCanceled(e)
                } catch (e: Throwable) {
                    onDownloadCanceled(TooManyErrorException(e))
                }
            }
            startAutoSaver()
        }
    }

    private suspend fun runTorrentSession() {
        val sm = sessionHolder.ensureStarted()
        val saveDir = File(downloadItem.folder).apply { mkdirs() }
        val dataDir = jobDataDir().apply { mkdirs() }
        var handle: TorrentHandle? = null
        try {
            _progressFlow.update {
                it.copy(statusText = "Connecting to peers & DHT...")
            }

            val torrentInfo = resolveTorrentInfo(dataDir)
            downloadItem.infoHash = torrentInfo.infoHash().toHex()
            if (downloadItem.name.isBlank() || downloadItem.name.startsWith("magnet")) {
                val resolvedName = torrentInfo.name()
                if (resolvedName.isNotBlank()) {
                    downloadItem.name = resolvedName
                    initializeDestination()
                }
            }

            val existing = sm.find(torrentInfo.infoHash())
            val activeHandle = if (existing != null && existing.isValid) {
                existing
            } else {
                val resumeDat = resumeFile()
                if (resumeDat.isFile) {
                    sm.download(torrentInfo, saveDir, resumeDat, null, null, TorrentFlags.AUTO_MANAGED)
                } else {
                    sm.download(torrentInfo, saveDir)
                }
                sm.find(torrentInfo.infoHash())
                    ?: error("Failed to attach torrent handle for ${torrentInfo.infoHash().toHex()}")
            }
            handle = activeHandle
            torrentHandle = activeHandle
            sessionHolder.registerHandle(activeHandle)

            attachTrackersAndAnnounce(activeHandle)
            applyFilePriorities(activeHandle, torrentInfo)
            applySpeedLimitToHandle(activeHandle)
            activeHandle.unsetFlags(TorrentFlags.PAUSED)
            activeHandle.setFlags(TorrentFlags.AUTO_MANAGED)
            activeHandle.resume()
            activeHandle.forceReannounce(0, -1, TorrentHandle.IGNORE_MIN_INTERVAL)
            activeHandle.forceDHTAnnounce()
            activeHandle.forceLSDAnnounce()
            onDownloadResumed()

            var seedingStartedAt: Long? = null
            val speedLimitRatio = downloadItem.seedRatioLimit
            val seedTimeMillis = downloadItem.seedingTimeMinutes * 60_000L

            while (activeDownloadScope?.isActive == true && activeHandle.isValid) {
                val st = activeHandle.status()
                val totalWanted = st.totalWanted().takeIf { it > 0 } ?: torrentInfo.totalSize()
                if (totalWanted > 0 && downloadItem.contentLength != totalWanted) {
                    downloadItem.contentLength = totalWanted
                }
                val doneBytes = st.totalWantedDone().coerceAtLeast(0L)
                val dlRate = st.downloadPayloadRate().toLong().coerceAtLeast(0L)
                val ulRate = st.uploadPayloadRate().toLong().coerceAtLeast(0L)
                val totalUp = st.allTimeUpload().coerceAtLeast(downloadItem.totalUploaded)
                downloadItem.totalUploaded = totalUp

                val peers = st.numPeers()
                val seeds = st.numSeeds()
                val isSeedingNow = st.isSeeding || st.isFinished
                val ratio = if (totalWanted > 0) totalUp.toFloat() / totalWanted.toFloat() else 0f

                val statusLine = if (isSeedingNow) {
                    val ratioStr = String.format("%.2f", ratio)
                    val targetStr = if (speedLimitRatio > 0f) " / ${String.format("%.2f", speedLimitRatio)}" else ""
                    "Seeding (ratio $ratioStr$targetStr · $peers peers · ↑ ${formatBytes(ulRate)}/s)"
                } else {
                    val err = st.errorCode()
                    if (err != null && err.isError) {
                        "Torrent error: ${err.message}"
                    } else {
                        "Torrent ($seeds seeds · $peers peers · ↓ ${formatBytes(dlRate)}/s)"
                    }
                }

                val chunks = if (st.hasMetadata() && activeHandle.isValid) {
                    buildChunkProgress(
                        handle = activeHandle,
                        totalPieces = torrentInfo.numPieces(),
                        totalBytes = totalWanted,
                        isDownloading = !isSeedingNow && dlRate > 0,
                    )
                } else {
                    emptyList()
                }

                _progressFlow.value = TorrentProgressSnapshot(
                    downloadedBytes = doneBytes,
                    totalBytes = totalWanted,
                    downloadSpeed = dlRate,
                    uploadSpeed = ulRate,
                    totalUploaded = totalUp,
                    peers = peers,
                    seeds = seeds,
                    isSeeding = isSeedingNow,
                    ratio = ratio,
                    statusText = statusLine,
                    chunks = chunks,
                )

                if (isSeedingNow) {
                    if (seedingStartedAt == null) {
                        seedingStartedAt = System.currentTimeMillis()
                    }
                    val ratioMet = speedLimitRatio >= 0f && ratio >= speedLimitRatio
                    val timeMet = seedTimeMillis > 0L && (System.currentTimeMillis() - seedingStartedAt) >= seedTimeMillis
                    val noSeedingWanted = speedLimitRatio <= 0f && seedTimeMillis <= 0L
                    // Also avoid getting stuck forever on existing items saved with old 1.0f default
                    // when no peers are downloading from us (0 B/s upload) and no min seed time is set.
                    val idleSeedingTimedOut = seedTimeMillis <= 0L &&
                        ulRate <= 0L &&
                        (System.currentTimeMillis() - seedingStartedAt) >= 4_000L
                    if (noSeedingWanted || ratioMet || timeMet || idleSeedingTimedOut) {
                        saveResumeState(activeHandle)
                        runCatching { activeHandle.pause() }
                        sessionHolder.unregisterHandle(activeHandle)
                        _isDownloadActive.value = false
                        onDownloadFinished()
                        return
                    }
                }

                delay(500.milliseconds)
            }
        } finally {
            handle?.let { activeHandle ->
                sessionHolder.unregisterHandle(activeHandle)
                runCatching {
                    if (activeHandle.isValid) {
                        activeHandle.pause()
                    }
                }
            }
            torrentHandle = null
            _isDownloadActive.value = false
        }
    }

    private suspend fun resolveTorrentInfo(dataDir: File): TorrentInfo {
        LibtorrentNativeLoader.prepare()
        val cached = cachedTorrentFile()
        if (cached.isFile) {
            return withContext(Dispatchers.IO) {
                TorrentInfo.bdecode(cached.readBytes())
            }
        }
        val link = downloadItem.link.trim()
        val bytes = if (TorrentDownloadCredentials.isMagnetLink(link)) {
            _progressFlow.update { it.copy(statusText = "Fetching magnet metadata...") }
            withContext(Dispatchers.IO) {
                sessionHolder.fetchMetadataBytes(link, 15)
            }
        } else {
            _progressFlow.update { it.copy(statusText = "Loading .torrent file...") }
            sessionHolder.loadTorrentBytes(link)
        }
        withContext(Dispatchers.IO) {
            cached.writeBytes(bytes)
        }
        return TorrentInfo.bdecode(bytes)
    }

    private fun attachTrackersAndAnnounce(handle: TorrentHandle) {
        val link = downloadItem.link.trim()
        val existingUrls = handle.trackers().mapTo(HashSet()) { it.url() }
        val magnetTrackers = if (TorrentDownloadCredentials.isMagnetLink(link)) {
            TorrentSessionHolder.extractMagnetTrackers(link)
        } else {
            emptyList()
        }
        val toAdd = (magnetTrackers + DEFAULT_PUBLIC_TRACKERS)
            .distinct()
            .filter { it !in existingUrls }
        for (trackerUrl in toAdd) {
            runCatching {
                handle.addTracker(AnnounceEntry(trackerUrl))
            }
        }
    }

    private fun applyFilePriorities(handle: TorrentHandle, info: TorrentInfo) {
        val selected = downloadItem.selectedFileIndices
        if (selected.isEmpty()) return
        val count = info.numFiles()
        val selectedSet = selected.toSet()
        val priorities = Array(count) { idx ->
            if (idx in selectedSet) Priority.DEFAULT else Priority.IGNORE
        }
        handle.prioritizeFiles(priorities)
    }

    private fun applySpeedLimitToHandle(handle: TorrentHandle) {
        val limit = downloadItem.speedLimit.toInt().coerceAtLeast(0)
        handle.setDownloadLimit(limit)
    }

    private fun saveResumeState(handle: TorrentHandle) {
        runCatching {
            if (handle.isValid) {
                handle.saveResumeData()
            }
        }
    }

    override suspend fun pause(throwable: Throwable) {
        controlMutex.tryLocked {
            torrentHandle?.let { handle ->
                saveResumeState(handle)
                runCatching { handle.pause() }
                sessionHolder.unregisterHandle(handle)
            }
            monitorJob?.cancelAndJoin()
            monitorJob = null
            activeDownloadScope = null
            onDownloadCanceled(throwable)
        }
    }

    override suspend fun saveState() {
        downloadManager.dlListDb.update(downloadItem)
    }

    override fun getDownloadedSize(): Long {
        val progress = _progressFlow.value.downloadedBytes
        if (progress > 0L) return progress
        return if (downloadItem.status == DownloadStatus.Completed && downloadItem.contentLength > 0) {
            downloadItem.contentLength
        } else {
            0L
        }
    }

    override suspend fun extraConfigsReceived(config: DownloadJobExtraConfig) {
        torrentHandle?.let { applySpeedLimitToHandle(it) }
    }

    override fun reloadSettings() {
        torrentHandle?.let { applySpeedLimitToHandle(it) }
    }

    override suspend fun changeConfig(
        updater: (IDownloadItem) -> Unit,
        extraConfig: DownloadJobExtraConfig?,
    ): IDownloadItem {
        updater(downloadItem)
        torrentHandle?.let { applySpeedLimitToHandle(it) }
        saveState()
        return downloadItem
    }

    override fun downloadRemoved(removeOutputFile: Boolean) {
        torrentHandle?.let { handle ->
            runCatching {
                if (handle.isValid) {
                    handle.pause()
                }
            }
            sessionHolder.unregisterHandle(handle)
        }
        runCatching {
            val hash = downloadItem.infoHash
            if (!hash.isNullOrBlank()) {
                kotlinx.coroutines.runBlocking {
                    val sm = sessionHolder.ensureStarted()
                    sm.find(Sha1Hash.parseHex(hash))?.let { sm.remove(it) }
                }
            }
        }
        jobDataDir().deleteRecursively()
        super.downloadRemoved(removeOutputFile)
    }

    companion object {
        private const val CHUNK_BUCKET_COUNT = 16

        private fun buildChunkProgress(
            handle: TorrentHandle,
            totalPieces: Int,
            totalBytes: Long,
            isDownloading: Boolean,
        ): List<TorrentChunkProgress> {
            if (!handle.isValid || totalPieces <= 0) return emptyList()
            val buckets = minOf(CHUNK_BUCKET_COUNT, totalPieces)
            val safeTotalBytes = totalBytes.coerceAtLeast(buckets.toLong())
            val result = ArrayList<TorrentChunkProgress>(buckets)
            for (b in 0 until buckets) {
                val startPiece = (b * totalPieces) / buckets
                val endPiece = ((b + 1) * totalPieces) / buckets
                val pieceSpan = (endPiece - startPiece).coerceAtLeast(1)
                // Sample up to 16 evenly spaced pieces per bucket to keep JNI calls fast & safe
                val samples = minOf(16, pieceSpan)
                var doneSamples = 0
                for (s in 0 until samples) {
                    val p = startPiece + (s * pieceSpan) / samples
                    if (handle.havePiece(p)) doneSamples++
                }
                val chunkLength = ((b + 1) * safeTotalBytes) / buckets - (b * safeTotalBytes) / buckets
                val chunkDone = (chunkLength * doneSamples) / samples
                val pct = ((doneSamples * 100) / samples).coerceIn(0, 100)
                val status = when {
                    doneSamples >= samples -> PartDownloadStatus.Completed
                    isDownloading && (doneSamples > 0 || b == 0) -> PartDownloadStatus.ReceivingData
                    else -> PartDownloadStatus.IDLE
                }
                result.add(
                    TorrentChunkProgress(
                        index = b,
                        downloadedBytes = chunkDone,
                        lengthBytes = chunkLength,
                        percent = pct,
                        status = status,
                    ),
                )
            }
            return result
        }

        private val DEFAULT_PUBLIC_TRACKERS = listOf(
            "udp://tracker.opentrackr.org:1337/announce",
            "udp://open.stealth.si:80/announce",
            "udp://tracker.torrent.eu.org:451/announce",
            "udp://exodus.desync.com:6969/announce",
            "udp://open.demonii.com:1337/announce",
        )

        private fun formatBytes(bytes: Long): String {
            return when {
                bytes >= 1_048_576 -> String.format("%.1f MB", bytes / 1_048_576.0)
                bytes >= 1_024 -> String.format("%.0f KB", bytes / 1_024.0)
                else -> "$bytes B"
            }
        }
    }
}
