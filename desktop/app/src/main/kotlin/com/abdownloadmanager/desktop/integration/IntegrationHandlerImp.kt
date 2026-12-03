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
import com.abdownloadmanager.shared.downloaderinui.yt_dlp.add.YtDlpUrlPatterns
import com.abdownloadmanager.shared.util.DownloadSystem
import com.abdownloadmanager.shared.util.FilenameFixer
import ir.amirab.downloader.NewDownloadItemProps
import ir.amirab.util.HttpUrlUtils
import ir.amirab.downloader.connection.proxy.Proxy
import ir.amirab.downloader.connection.proxy.ProxyType
import ir.amirab.downloader.downloaditem.EmptyContext
import ir.amirab.downloader.downloaditem.hls.HLSDownloadCredentials
import ir.amirab.downloader.downloaditem.http.HttpDownloadCredentials
import ir.amirab.downloader.downloaditem.yt_dlp.YtDlpDownloadCredentials
import ir.amirab.downloader.queue.QueueManager
import ir.amirab.downloader.utils.OnDuplicateStrategy
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class IntegrationHandlerImp : IntegrationHandler, KoinComponent {
    val appComponent by inject<AppComponent>()
    val downloadSystem by inject<DownloadSystem>()
    val queueManager by inject<QueueManager>()
    val appSettings by inject<AppRepository>()
    private val downloaderInUiRegistry by inject<DownloaderInUiRegistry>()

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
