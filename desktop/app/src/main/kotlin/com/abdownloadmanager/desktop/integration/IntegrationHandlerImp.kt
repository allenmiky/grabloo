package com.abdownloadmanager.desktop.integration

import com.abdownloadmanager.desktop.AppComponent
import com.abdownloadmanager.desktop.repository.AppRepository
import com.abdownloadmanager.integration.IntegrationHandler
import com.abdownloadmanager.integration.model.*
import com.abdownloadmanager.shared.downloaderinui.BasicDownloadItem
import com.abdownloadmanager.shared.downloaderinui.DownloaderInUiRegistry
import com.abdownloadmanager.shared.pages.adddownload.AddDownloadCredentialsInUiProps
import com.abdownloadmanager.shared.pages.adddownload.ImportOptions
import com.abdownloadmanager.shared.pages.adddownload.SilentImportOptions
import com.abdownloadmanager.shared.binarymanager.BinaryDownloadService
import com.abdownloadmanager.shared.downloaderinui.yt_dlp.HlsMasterProbe
import com.abdownloadmanager.shared.downloaderinui.yt_dlp.VideoQualityOptions
import com.abdownloadmanager.shared.downloaderinui.yt_dlp.add.YtDlpUrlPatterns
import com.abdownloadmanager.shared.util.DownloadSystem
import com.abdownloadmanager.shared.util.FilenameFixer
import ir.amirab.downloader.NewDownloadItemProps
import ir.amirab.downloader.connection.HttpDownloaderClient
import ir.amirab.util.HttpUrlUtils
import ir.amirab.util.binarymanager.Binaries
import ir.amirab.downloader.connection.proxy.Proxy
import ir.amirab.downloader.connection.proxy.ProxyType
import ir.amirab.downloader.downloaditem.EmptyContext
import ir.amirab.downloader.downloaditem.hls.HLSDownloadCredentials
import ir.amirab.downloader.downloaditem.http.HttpDownloadCredentials
import ir.amirab.downloader.downloaditem.yt_dlp.YtDlpCli
import ir.amirab.downloader.downloaditem.yt_dlp.YtDlpDownloadCredentials
import ir.amirab.downloader.downloaditem.yt_dlp.YtDlpFormat
import ir.amirab.downloader.queue.QueueManager
import ir.amirab.downloader.utils.OnDuplicateStrategy
import okio.Buffer
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.ConcurrentHashMap

class IntegrationHandlerImp : IntegrationHandler, KoinComponent {
    val appComponent by inject<AppComponent>()
    val downloadSystem by inject<DownloadSystem>()
    val queueManager by inject<QueueManager>()
    val appSettings by inject<AppRepository>()
    private val downloaderInUiRegistry by inject<DownloaderInUiRegistry>()
    private val binaryDownloadService by inject<BinaryDownloadService>()
    private val httpClient by inject<HttpDownloaderClient>()

    private data class CachedProbe(
        val atMs: Long,
        val response: ProbeQualitiesResponse,
    )

    private val probeCache = ConcurrentHashMap<String, CachedProbe>()
    private val probeCacheTtlMs = 5 * 60 * 1000L

    override suspend fun probeQualities(request: ProbeQualitiesRequest): ProbeQualitiesResponse {
        val link = request.link.trim()
        if (link.isEmpty()) return ProbeQualitiesResponse()
        val cached = probeCache[link]
        val now = System.currentTimeMillis()
        if (cached != null && now - cached.atMs < probeCacheTtlMs) {
            return cached.response
        }
        val downloaderProxy = request.browserProxy.toDownloaderProxy()
        if (looksLikeHlsUrl(link)) {
            val directHls = runCatching {
                probeHlsMasterDirectly(link, request.headers, downloaderProxy)
            }.getOrNull()
            if (directHls != null && directHls.qualities.isNotEmpty()) {
                probeCache[link] = CachedProbe(now, directHls)
                return directHls
            }
        }
        val binDir = binaryDownloadService.binDir
        if (!runCatching { YtDlpCli.requireBinary(Binaries.getYtDlpPath(binDir)) }.isSuccess) {
            return ProbeQualitiesResponse()
        }
        val info = runCatching {
            YtDlpCli.fetchVideoInfo(
                binaryPath = Binaries.getYtDlpPath(binDir),
                link = link,
                ytCookies = request.ytCookies,
                headers = request.headers,
                proxy = downloaderProxy?.let { p ->
                    val scheme = if (p.type == ProxyType.SOCKS) "socks5" else "http"
                    "$scheme://${p.host}:${p.port}"
                },
            )
        }.getOrNull() ?: return ProbeQualitiesResponse()

        val variantUrls = if (info.formats.isNotEmpty() && info.formats.all { it.isHls }) {
            info.formats.mapNotNull { it.url }.filter { it != link }.distinct()
        } else {
            emptyList()
        }
        val response = buildProbeResponse(
            formats = info.formats,
            title = info.title.takeIf { it.isNotBlank() },
            variantUrls = variantUrls,
        )
        if (response.qualities.isNotEmpty()) {
            probeCache[link] = CachedProbe(now, response)
        }
        return response
    }

    private suspend fun probeHlsMasterDirectly(
        link: String,
        headers: Map<String, String>?,
        proxy: Proxy?,
    ): ProbeQualitiesResponse? {
        val credentials = HttpDownloadCredentials(
            link = link,
            headers = headers,
            browserProxy = proxy,
        )
        return httpClient.connect(credentials, null, null).use { connection ->
            if (!connection.responseInfo.isSuccessFul) return@use null
            val contentLength = connection.responseInfo.contentLength
            if (contentLength != null && contentLength > MAX_PROBE_MANIFEST_BYTES) return@use null
            val buffer = Buffer()
            while (buffer.size < MAX_PROBE_MANIFEST_BYTES) {
                val read = connection.source.read(buffer, MAX_PROBE_MANIFEST_BYTES - buffer.size)
                if (read == -1L) break
            }
            val text = buffer.readUtf8()
            val finalUrl = connection.responseInfo.requestUrl
            val parsed = HlsMasterProbe.parseMasterPlaylist(finalUrl, text) ?: return@use null
            buildProbeResponse(
                formats = parsed.formats,
                variantUrls = parsed.variantUrls,
            )
        }
    }

    private fun looksLikeHlsUrl(url: String): Boolean {
        return url.contains(".m3u8", ignoreCase = true) ||
            Regex("""[/?=&](?:hls|m3u8)(?:[/?=&]|$)""", RegexOption.IGNORE_CASE).containsMatchIn(url)
    }

    private fun buildProbeResponse(
        formats: List<YtDlpFormat>,
        title: String? = null,
        variantUrls: List<String> = emptyList(),
    ): ProbeQualitiesResponse {
        val options = VideoQualityOptions.getAvailableQualities(formats)
        val audioExt = formats
            .firstOrNull { !it.hasVideo && it.hasAudio }
            ?.extension
            ?: "m4a"
        val models = options.map { opt ->
            val isAudio = opt.id == VideoQualityOptions.AUDIO_ONLY.id
            val heightRes = Regex("^(\\d{3,4})p").find(opt.id)?.groupValues?.get(1)?.let { "${it}p" }
            ProbedQualityModel(
                id = opt.id,
                label = opt.label,
                formatSelector = opt.formatSelector,
                fileSizeBytes = opt.fileSizeBytes,
                isAlternative = opt.isAlternative,
                isAudioOnly = isAudio,
                resolution = heightRes,
                extension = if (isAudio) audioExt else "mp4",
            )
        }
        val hasAudioOption = models.any { it.isAudioOnly }
        val finalModels = if (!hasAudioOption && models.any { it.id != VideoQualityOptions.BEST.id }) {
            models + ProbedQualityModel(
                id = VideoQualityOptions.AUDIO_ONLY.id,
                label = VideoQualityOptions.AUDIO_ONLY.label,
                formatSelector = VideoQualityOptions.AUDIO_ONLY.formatSelector,
                isAudioOnly = true,
                extension = audioExt,
            )
        } else {
            models
        }
        return ProbeQualitiesResponse(
            title = title,
            qualities = finalModels,
            variantUrls = variantUrls,
        )
    }

    override suspend fun addDownloadByGui(
        request: AddDownloadsFromIntegration
    ) {
        val list = request.items
        val options = request.options
        appComponent.externalCredentialComingIntoApp(
            list.map {
                convertToDownloadSystemCredentials(it)
            },
            options = ImportOptions(
                silentImport = if (options.silentAdd) {
                    SilentImportOptions(
                        silentDownload = options.silentStart
                    )
                } else null
            )
        )
    }

    override fun listQueues(): List<ApiQueueModel> {
        return queueManager.getAll().map { downloadQueue ->
            val queueModel = downloadQueue.getQueueModel()
            ApiQueueModel(id = queueModel.id, name = queueModel.name)
        }
    }

    override suspend fun addDownload(task: NewDownloadTask): Long {
        val addDownloaderInUiProps = convertToDownloadSystemCredentials(task.downloadSource)
        val downloaderInUi = downloaderInUiRegistry.getDownloaderOf(
            addDownloaderInUiProps.credentials
        ) ?: error("Downloader for ${addDownloaderInUiProps.credentials::class.qualifiedName} not found")
        val resolvedName = task.name?.takeIf { it.isNotBlank() }
            ?: addDownloaderInUiProps.extraConfig.getAndFixSuggestedName()?.takeIf { it.isNotBlank() }
            ?: HttpUrlUtils.extractNameFromLink(task.downloadSource.link)
                ?.takeIf { it.isNotBlank() }
                ?.let(FilenameFixer::fix)
            ?: "download"
        val downloadItem = downloaderInUi.createBareDownloadItem(
            addDownloaderInUiProps.credentials,
            basicDownloadItem = BasicDownloadItem(
                folder = task.folder ?: appSettings.saveLocation.value,
                name = resolvedName,
            ),
        )
        val id = downloadSystem.addDownload(
            newDownload = NewDownloadItemProps(
                downloadItem = downloadItem,
                onDuplicateStrategy = OnDuplicateStrategy.default(),
                extraConfig = null,
                context = EmptyContext,
            ),
            queueId = task.queueId,
            categoryId = task.categoryId,
        )
        val queueId = task.queueId
        // either start the queue or manually start the download
        // both of them at the same time is not good idea
        if (task.startQueue && queueId != null) {
            val queue = queueManager.getQueue(queueId)
            queue.start()
        } else {
            if (task.startDownload) {
                downloadSystem.userManualResume(id)
            }
        }
        return id
    }

    companion object {
        private const val MAX_PROBE_MANIFEST_BYTES = 256 * 1024L

        private fun convertToDownloadSystemCredentials(it: IDownloadCredentialsFromIntegration): AddDownloadCredentialsInUiProps {
            val browserProxy = when (it) {
                is HttpDownloadCredentialsFromIntegration -> it.browserProxy.toDownloaderProxy()
                is HLSDownloadCredentialsFromIntegration -> it.browserProxy.toDownloaderProxy()
                is YtDlpDownloadCredentialsFromIntegration -> it.browserProxy.toDownloaderProxy()
            }
            val cleanSuggestedName = it.suggestedName?.trim()?.takeIf { s -> s.isNotEmpty() }
            val credentials = when (it) {
                is HttpDownloadCredentialsFromIntegration -> {
                    // Detect yt-dlp supported URLs (YouTube, Vimeo, Twitch, etc.)
                    if (YtDlpUrlPatterns.isYtDlpSupported(it.link)) {
                        YtDlpDownloadCredentials(
                            link = it.link,
                            headers = it.headers,
                            downloadPage = it.downloadPage,
                            title = cleanSuggestedName,
                            browserProxy = browserProxy,
                            selectedFormatId = it.selectedFormatId,
                            selectedQualityId = it.selectedQualityId,
                        )
                    } else {
                        HttpDownloadCredentials(
                            link = it.link,
                            headers = it.headers,
                            downloadPage = it.downloadPage,
                            browserProxy = browserProxy,
                        )
                    }
                }

                is HLSDownloadCredentialsFromIntegration -> {
                    HLSDownloadCredentials(
                        link = it.link,
                        headers = it.headers,
                        downloadPage = it.downloadPage,
                        browserProxy = browserProxy,
                    )
                }

                is YtDlpDownloadCredentialsFromIntegration -> {
                    YtDlpDownloadCredentials(
                        link = it.link,
                        headers = it.headers,
                        downloadPage = it.downloadPage,
                        title = it.title?.trim()?.takeIf { s -> s.isNotEmpty() } ?: cleanSuggestedName,
                        thumbnailUrl = it.thumbnailUrl,
                        ytCookies = it.ytCookies,
                        browserProxy = browserProxy,
                        selectedFormatId = it.selectedFormatId,
                        selectedQualityId = it.selectedQualityId,
                    )
                }
            }
            return AddDownloadCredentialsInUiProps(
                credentials = credentials,
                extraConfig = AddDownloadCredentialsInUiProps.Configs(
                    suggestedName = cleanSuggestedName,
                )
            )
        }

        private fun BrowserProxyFromIntegration?.toDownloaderProxy(): Proxy? {
            val value = this ?: return null
            if (!value.isUsable) return null
            val type = when (value.type?.lowercase()) {
                "socks", "socks5", "socks4" -> ProxyType.SOCKS
                else -> ProxyType.HTTP
            }
            return Proxy(
                type = type,
                host = value.host!!,
                port = value.port!!,
                username = value.username?.takeIf { it.isNotBlank() },
                password = value.password?.takeIf { it.isNotBlank() },
            )
        }
    }
}
