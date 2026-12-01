package ir.amirab.downloader.downloaditem.torrent

import ir.amirab.downloader.connection.HttpDownloaderClient
import ir.amirab.downloader.downloaditem.http.HttpDownloadCredentials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.buffer
import org.libtorrent4j.SessionManager
import org.libtorrent4j.SessionParams
import org.libtorrent4j.SettingsPack
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentInfo
import java.io.File
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap

@Serializable
private data class CachedTorrentFileEntry(
    val index: Int,
    val path: String,
    val size: Long,
)

@Serializable
private data class CachedTorrentInfo(
    val name: String,
    val totalSize: Long,
    val infoHash: String,
    val files: List<CachedTorrentFileEntry>,
    val isMagnet: Boolean,
)

private fun TorrentResponseInfo.toCached(): CachedTorrentInfo = CachedTorrentInfo(
    name = name,
    totalSize = totalSize,
    infoHash = infoHash,
    files = files.map { CachedTorrentFileEntry(it.index, it.path, it.size) },
    isMagnet = isMagnet,
)

private fun CachedTorrentInfo.toResponse(): TorrentResponseInfo = TorrentResponseInfo(
    name = name,
    totalSize = totalSize,
    infoHash = infoHash,
    files = files.map { TorrentFileEntry(it.index, it.path, it.size) },
    isMagnet = isMagnet,
)

/**
 * Magnet metadata is expensive to fetch (trackers + DHT). Cache it by infohash so
 * re-checking the same link is instant and does not even start the native session.
 */
private object TorrentMetadataCache {
    private val json = Json { ignoreUnknownKeys = true }
    private val memory = ConcurrentHashMap<String, TorrentResponseInfo>()
    private val dir = File(System.getProperty("java.io.tmpdir"), "grabbo-torrent-meta-cache")

    fun get(infoHash: String?): TorrentResponseInfo? {
        val key = normalize(infoHash) ?: return null
        memory[key]?.let { return it }
        val file = File(dir, "$key.json")
        if (!file.isFile) return null
        return runCatching { json.decodeFromString<CachedTorrentInfo>(file.readText()).toResponse() }
            .getOrElse { null }
            ?.also { memory[key] = it }
    }

    fun put(info: TorrentResponseInfo) {
        val key = normalize(info.infoHash) ?: return
        memory[key] = info
        runCatching {
            dir.mkdirs()
            val file = File(dir, "$key.json")
            val temp = File(dir, "$key.json.tmp")
            temp.writeText(json.encodeToString(info.toCached()))
            if (file.exists()) {
                file.delete()
            }
            if (!temp.renameTo(file)) {
                temp.copyTo(file, overwrite = true)
                temp.delete()
            }
        }
    }

    private fun normalize(hash: String?): String? {
        return hash?.trim()?.uppercase()
            ?.replace(Regex("[^A-Z0-9]"), "")
            ?.takeIf { it.isNotBlank() }
    }
}

/**
 * libtorrent4j's SWIG classes call System.loadLibrary("torrent4j"), which does
 * not look inside our dependency jars. The library also supports an explicit
 * absolute path via the "libtorrent4j.jni.path" system property, so extract the
 * bundled binary once before any JNI class is initialized.
 */
internal object LibtorrentNativeLoader {
    @Volatile
    private var prepared = false

    fun prepare() {
        if (prepared) return
        synchronized(this) {
            if (prepared) return
            if (!System.getProperty("libtorrent4j.jni.path", "").isNullOrBlank()) {
                prepared = true
                return
            }
            val resource = nativeResource() ?: return
            val stream = LibtorrentNativeLoader::class.java.classLoader
                ?.getResourceAsStream(resource)
                ?: return
            val dir = File(System.getProperty("java.io.tmpdir"), "grabbo-libtorrent4j")
            dir.mkdirs()
            val fileName = resource.substringAfterLast('/')
            val target = File(dir, fileName)
            val temp = File(dir, "$fileName.tmp")
            stream.use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            }
            if (target.exists()) {
                target.delete()
            }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            System.setProperty("libtorrent4j.jni.path", target.absolutePath)
            prepared = true
        }
    }

    private fun nativeResource(): String? {
        val os = System.getProperty("os.name")?.lowercase() ?: return null
        val arch = System.getProperty("os.arch")?.lowercase().orEmpty()
        val isArm = arch.contains("aarch64") || arch.contains("arm")
        return when {
            os.contains("windows") -> "lib/x86_64/libtorrent4j.dll"
            os.contains("mac") || os.contains("darwin") ->
                if (isArm) "lib/arm64/libtorrent4j.dylib" else null
            os.contains("linux") ->
                if (isArm) "lib/arm/libtorrent4j.so" else "lib/x86_64/libtorrent4j.so"
            else -> null
        }
    }
}

/**
 * Shared libtorrent4j SessionManager holder.
 * Starts lazily on first torrent/magnet operation so non-torrent app launches pay zero overhead.
 */
class TorrentSessionHolder(
    private val httpClient: Lazy<HttpDownloaderClient>,
) {
    private val startMutex = Mutex()
    // SessionManager touches libtorrent4j JNI as soon as it is constructed.
    // Keep it lazy so HTTP-only launches do not require the native library.
    private val sessionManager by lazy {
        LibtorrentNativeLoader.prepare()
        SessionManager()
    }

    @Volatile
    private var started = false

    @Volatile
    private var shutdownHookRegistered = false

    @Volatile
    private var stopInProgress = false

    @Volatile
    private var stopCompleted = false

    private val stopLock = Any()

    // Track all active torrent handles to clean them up before stopping the session
    private val activeHandles = mutableSetOf<TorrentHandle>()
    private val handlesLock = Any()

    private val metadataMutex = Mutex()

    private fun fastSettings(): SettingsPack = SettingsPack().apply {
        setEnableDht(true)
        setEnableLsd(true)
        setBoolean(org.libtorrent4j.swig.settings_pack.bool_types.enable_upnp.swigValue(), true)
        setBoolean(org.libtorrent4j.swig.settings_pack.bool_types.enable_natpmp.swigValue(), true)
        setBoolean(org.libtorrent4j.swig.settings_pack.bool_types.announce_to_all_trackers.swigValue(), true)
        setBoolean(org.libtorrent4j.swig.settings_pack.bool_types.announce_to_all_tiers.swigValue(), true)
        listenInterfaces("0.0.0.0:0,[::]:0")
        setDhtBootstrapNodes(DHT_BOOTSTRAP_NODES)
        connectionsLimit(200)
        activeDhtLimit(100)
    }

    private suspend fun fetchMagnetBytes(
        link: String,
        timeoutSeconds: Int,
        tempDir: File,
    ): ByteArray? = metadataMutex.withLock {
        val sm = ensureStarted()
        withContext(Dispatchers.IO) {
            sm.fetchMagnet(link, timeoutSeconds, tempDir)
        }
    }

    suspend fun ensureStarted(): SessionManager {
        // Must run before SettingsPack/TorrentInfo/SessionManager touch JNI.
        // Putting it only inside the lazy sessionManager was too late: SettingsPack
        // was created first and initialized libtorrent_jni without our native path.
        LibtorrentNativeLoader.prepare()
        if (started && sessionManager.isRunning) return sessionManager
        return startMutex.withLock {
            if (!started || !sessionManager.isRunning) {
                withContext(Dispatchers.IO) {
                    val settings = fastSettings()
                    sessionManager.start(SessionParams(settings))
                    started = true
                    // Reset stop flags when session is (re)started
                    stopInProgress = false
                    stopCompleted = false
                    if (!shutdownHookRegistered) {
                        shutdownHookRegistered = true
                        runCatching {
                            Runtime.getRuntime().addShutdownHook(Thread {
                                // stop() already spawns a non-daemon thread and joins it,
                                // so this hook itself just needs to call stop() directly.
                                runCatching { stop() }
                            }.also { it.name = "libtorrent-shutdown-hook" })
                        }
                    }
                }
            }
            sessionManager
        }
    }

    suspend fun fetchMetadataBytes(
        link: String,
        timeoutSeconds: Int = 15,
    ): ByteArray {
        val trimmed = link.trim()
        require(TorrentDownloadCredentials.isMagnetLink(trimmed)) {
            "fetchMetadataBytes only accepts magnet links"
        }
        val tempDir = File(System.getProperty("java.io.tmpdir"), "grabbo-torrent-meta").apply {
            mkdirs()
        }
        return fetchMagnetBytes(trimmed, timeoutSeconds, tempDir)
            ?: error("Timed out fetching magnet metadata after ${timeoutSeconds}s")
    }

    suspend fun fetchMetadata(
        link: String,
        timeoutSeconds: Int = 15,
    ): TorrentResponseInfo {
        val trimmed = link.trim()
        // TorrentInfo.bdecode() touches JNI too, so prepare the native library for
        // local/URL .torrent files as well (not only magnet/session paths).
        LibtorrentNativeLoader.prepare()
        val isMagnet = TorrentDownloadCredentials.isMagnetLink(trimmed)
        if (isMagnet) {
            TorrentMetadataCache.get(TorrentSessionHolder.extractMagnetInfoHash(trimmed))
                ?.let { return it }
        }
        val ti: TorrentInfo = if (isMagnet) {
            val tempDir = File(System.getProperty("java.io.tmpdir"), "grabbo-torrent-meta").apply {
                mkdirs()
            }
            val bytes = fetchMagnetBytes(trimmed, timeoutSeconds, tempDir)
                ?: error("Timed out fetching magnet metadata after ${timeoutSeconds}s")
            TorrentInfo.bdecode(bytes)
        } else {
            val torrentBytes = loadTorrentBytes(trimmed)
            TorrentInfo.bdecode(torrentBytes)
        }
        val result = torrentInfoToResponse(ti, isMagnet)
        if (isMagnet) {
            TorrentMetadataCache.put(result)
        }
        return result
    }

    suspend fun loadTorrentBytes(link: String): ByteArray = withContext(Dispatchers.IO) {
        val trimmed = link.trim()
        val localFile = File(trimmed)
        if (localFile.isFile) {
            return@withContext localFile.readBytes()
        }
        val response = httpClient.value.connect(
            credentials = HttpDownloadCredentials(link = trimmed),
            start = null,
            end = null,
        )
        response.use { conn ->
            conn.source.buffer().use { it.readByteArray() }
        }
    }

fun registerHandle(handle: TorrentHandle) {
        synchronized(handlesLock) {
            activeHandles.add(handle)
        }
    }

    fun unregisterHandle(handle: TorrentHandle) {
        synchronized(handlesLock) {
            activeHandles.remove(handle)
        }
    }

    private fun removeAllHandles(sm: SessionManager) {
        val handlesToRemove = synchronized(handlesLock) {
            activeHandles.toList().also { activeHandles.clear() }
        }
        for (handle in handlesToRemove) {
            runCatching {
                if (handle.isValid) {
                    sm.remove(handle)
                }
            }
        }
    }

    fun stop() {
        // Fast-path check before acquiring lock
        if (!started || stopCompleted) return

        synchronized(stopLock) {
            if (stopCompleted || stopInProgress) return
            stopInProgress = true
        }

        // Mark as not started to prevent re-entrant calls from thinking session is active
        started = false

        // libtorrent4j's stop() sends an async abort to the internal io_service and waits.
        // On Linux the C++ destructor can SIGSEGV if the JVM finalizer threads race with
        // the native io_service teardown. Running stop() on a fresh non-daemon Thread and
        // joining gives the native side a clean window to unwind before we return.
        val t = Thread {
            runCatching {
                if (sessionManager.isRunning) {
                    // Remove all torrent handles before stopping the session to prevent SIGSEGV
                    val sm = sessionManager
                    removeAllHandles(sm)
                    sm.stop()
                }
            }
        }
        t.isDaemon = false
        t.name = "libtorrent-stop"
        t.start()
        runCatching { t.join(8_000L) }  // wait up to 8 s; if it hangs we bail

        synchronized(stopLock) {
            stopInProgress = false
            stopCompleted = true
        }
    }

    companion object {
        const val DHT_BOOTSTRAP_NODES =
            "router.bittorrent.com:6881,router.utorrent.com:6881,dht.transmissionbt.com:6881"

        fun torrentInfoToResponse(ti: TorrentInfo, isMagnet: Boolean): TorrentResponseInfo {
            val filesStorage = ti.files()
            val numFiles = filesStorage.numFiles()
            val entries = (0 until numFiles).map { idx ->
                TorrentFileEntry(
                    index = idx,
                    path = filesStorage.filePath(idx),
                    size = filesStorage.fileSize(idx),
                )
            }
            return TorrentResponseInfo(
                name = ti.name().ifBlank { "torrent" },
                totalSize = ti.totalSize(),
                infoHash = ti.infoHash().toHex(),
                files = entries,
                isMagnet = isMagnet,
            )
        }

        fun extractMagnetDisplayName(magnetUri: String): String? {
            val dnParam = magnetUri.substringAfter('?', "")
                .split('&')
                .firstOrNull { it.startsWith("dn=", ignoreCase = true) }
                ?.substringAfter('=')
                ?: return null
            return runCatching {
                URLDecoder.decode(dnParam, StandardCharsets.UTF_8.name())
            }.getOrNull()?.takeIf { it.isNotBlank() }
        }

        fun extractMagnetInfoHash(magnetUri: String): String? {
            val xtParam = magnetUri.substringAfter('?', "")
                .split('&')
                .firstOrNull { it.startsWith("xt=urn:btih:", ignoreCase = true) }
                ?: return null
            return xtParam.substringAfter("xt=urn:btih:", "").takeIf { it.isNotBlank() }
        }

        fun extractMagnetTrackers(magnetUri: String): List<String> {
            return magnetUri.substringAfter('?', "")
                .split('&')
                .filter { it.startsWith("tr=", ignoreCase = true) }
                .mapNotNull { param ->
                    val raw = param.substringAfter('=')
                    runCatching {
                        URLDecoder.decode(raw, StandardCharsets.UTF_8.name())
                    }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
                }
                .distinct()
        }
    }
}
