package com.abdownloadmanager.shared.downloaderinui.torrent

import com.abdownloadmanager.shared.downloaderinui.BasicDownloadItem
import com.abdownloadmanager.shared.downloaderinui.DownloadSize
import com.abdownloadmanager.shared.downloaderinui.DownloaderInUi
import com.abdownloadmanager.shared.downloaderinui.edit.DownloadConflictDetector
import com.abdownloadmanager.shared.downloaderinui.edit.EditDownloadChecker
import com.abdownloadmanager.shared.downloaderinui.torrent.add.TorrentNewDownloadInputs
import com.abdownloadmanager.shared.downloaderinui.torrent.add.TorrentNewDownloadUIChecker
import com.abdownloadmanager.shared.downloaderinui.torrent.edit.TorrentEditDownloadChecker
import com.abdownloadmanager.shared.downloaderinui.torrent.edit.TorrentEditDownloadInputs
import com.abdownloadmanager.shared.util.DownloadSystem
import com.abdownloadmanager.shared.util.SizeAndSpeedUnitProvider
import ir.amirab.downloader.downloaditem.IDownloadCredentials
import ir.amirab.downloader.downloaditem.torrent.ITorrentCredentials
import ir.amirab.downloader.downloaditem.torrent.TorrentDownloadCredentials
import ir.amirab.downloader.downloaditem.torrent.TorrentDownloadItem
import ir.amirab.downloader.downloaditem.torrent.TorrentDownloadJob
import ir.amirab.downloader.downloaditem.torrent.TorrentDownloader
import ir.amirab.downloader.downloaditem.torrent.TorrentResponseInfo
import ir.amirab.downloader.downloaditem.torrent.TorrentSessionHolder
import ir.amirab.downloader.monitor.ExplicitProgressProcessingDownloadItemState
import ir.amirab.downloader.monitor.ProcessingDownloadItemFactoryInputs
import ir.amirab.downloader.monitor.ProcessingDownloadItemState
import ir.amirab.downloader.monitor.UiRangedPart
import ir.amirab.downloader.utils.calcPercent
import ir.amirab.util.compose.StringSource
import ir.amirab.util.compose.asStringSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow

class TorrentDownloaderInUi(
    downloader: TorrentDownloader,
    private val sessionHolder: TorrentSessionHolder,
    private val sizeAndSpeedUnitProvider: SizeAndSpeedUnitProvider,
) : DownloaderInUi<
        TorrentDownloadCredentials,
        TorrentResponseInfo,
        DownloadSize.Bytes,
        TorrentLinkChecker,
        TorrentDownloadItem,
        TorrentNewDownloadInputs,
        TorrentEditDownloadInputs,
        TorrentItemToCredentialMapper,
        TorrentDownloadJob,
        TorrentDownloader,
        >(downloader) {

    override val name: StringSource = "Torrent / Magnet".asStringSource()

    override fun acceptDownloadCredentials(item: IDownloadCredentials): Boolean {
        return item is ITorrentCredentials
    }

    override fun supportsThisLink(link: String): Boolean {
        return TorrentDownloadCredentials.isTorrentOrMagnetLink(link)
    }

    override fun createMinimumCredentials(link: String): TorrentDownloadCredentials {
        return TorrentDownloadCredentials(
            link = link,
            infoHash = if (TorrentDownloadCredentials.isMagnetLink(link)) {
                TorrentSessionHolder.extractMagnetInfoHash(link)
            } else null,
        )
    }

    override fun createBareDownloadItem(
        credentials: TorrentDownloadCredentials,
        basicDownloadItem: BasicDownloadItem,
    ): TorrentDownloadItem {
        return TorrentDownloadItem.createWithCredentials(
            credentials = credentials,
            id = -1,
            folder = basicDownloadItem.folder,
            name = basicDownloadItem.name,
            contentLength = basicDownloadItem.contentLength,
            preferredConnectionCount = basicDownloadItem.preferredConnectionCount,
            speedLimit = basicDownloadItem.speedLimit,
            fileChecksum = basicDownloadItem.fileChecksum,
        )
    }

    override fun createLinkChecker(initialCredentials: TorrentDownloadCredentials): TorrentLinkChecker {
        return TorrentLinkChecker(
            credentials = initialCredentials,
            sessionHolder = sessionHolder,
        )
    }

    override fun newDownloadUiChecker(
        initialCredentials: TorrentDownloadCredentials,
        initialFolder: String,
        initialName: String,
        downloadSystem: DownloadSystem,
        scope: CoroutineScope,
    ): TorrentNewDownloadUIChecker {
        return TorrentNewDownloadUIChecker(
            initCredentials = initialCredentials,
            linkCheckerFactory = this,
            initialFolder = initialFolder,
            initialName = initialName,
            downloadSystem = downloadSystem,
            scope = scope,
        )
    }

    override fun createEditDownloadChecker(
        currentDownloadItem: MutableStateFlow<TorrentDownloadItem>,
        editedDownloadItem: MutableStateFlow<TorrentDownloadItem>,
        linkChecker: TorrentLinkChecker,
        conflictDetector: DownloadConflictDetector,
        scope: CoroutineScope,
    ): EditDownloadChecker<TorrentDownloadItem, TorrentDownloadCredentials, TorrentResponseInfo, DownloadSize.Bytes, TorrentLinkChecker> {
        return TorrentEditDownloadChecker(
            currentDownloadItem = currentDownloadItem,
            editedDownloadItem = editedDownloadItem,
            linkChecker = linkChecker,
            conflictDetector = conflictDetector,
            scope = scope,
        )
    }

    override fun createNewDownloadInputs(
        initialCredentials: TorrentDownloadCredentials,
        initialFolder: String,
        initialName: String,
        downloadSystem: DownloadSystem,
        scope: CoroutineScope,
    ): TorrentNewDownloadInputs {
        return TorrentNewDownloadInputs(
            downloadUiChecker = newDownloadUiChecker(
                initialCredentials = initialCredentials,
                initialFolder = initialFolder,
                initialName = initialName,
                downloadSystem = downloadSystem,
                scope = scope,
            ),
            sizeAndSpeedUnitProvider = sizeAndSpeedUnitProvider,
            scope = scope,
        )
    }

    override fun createEditDownloadInputs(
        currentDownloadItem: MutableStateFlow<TorrentDownloadItem>,
        editedDownloadItem: MutableStateFlow<TorrentDownloadItem>,
        conflictDetector: DownloadConflictDetector,
        scope: CoroutineScope,
    ): TorrentEditDownloadInputs {
        return TorrentEditDownloadInputs(
            currentDownloadItem = currentDownloadItem,
            editedDownloadItem = editedDownloadItem,
            mapper = TorrentItemToCredentialMapper(),
            conflictDetector = conflictDetector,
            linkCheckerFactory = this,
            editDownloadCheckerFactory = this,
            scope = scope,
            sizeAndSpeedUnitProvider = sizeAndSpeedUnitProvider,
        )
    }

    override fun createProcessingDownloadItemState(
        props: ProcessingDownloadItemFactoryInputs<TorrentDownloadJob>,
    ): ProcessingDownloadItemState {
        val job = props.downloadJob
        val item = job.downloadItem
        val snap = job.progressFlow.value
        val total = snap.totalBytes.takeIf { it > 0 } ?: item.contentLength
        val downloaded = snap.downloadedBytes
        val speed = if (snap.isSeeding) snap.uploadSpeed else snap.downloadSpeed.takeIf { it > 0 } ?: props.speed
        val percent = if (total > 0) calcPercent(downloaded, total) else null
        val uiParts = if (snap.chunks.isNotEmpty()) {
            val partSpace = 1f / snap.chunks.size
            snap.chunks.map { chunk ->
                UiRangedPart(
                    id = chunk.index.toLong(),
                    status = chunk.status,
                    howMuchProceed = chunk.downloadedBytes,
                    percent = chunk.percent,
                    length = chunk.lengthBytes,
                    partSpace = partSpace,
                )
            }
        } else {
            emptyList()
        }

        return ExplicitProgressProcessingDownloadItemState(
            id = job.id,
            name = item.name,
            folder = item.folder,
            status = job.status.value,
            speed = speed,
            supportResume = true,
            contentLength = total,
            parts = uiParts,
            downloadLink = item.link,
            saveLocation = item.name,
            dateAdded = item.dateAdded,
            startTime = item.startTime ?: 0,
            completeTime = item.completeTime ?: 0,
            isWaiting = props.isWaiting,
            progress = downloaded,
            percent = percent,
            processStatusText = snap.statusText,
        )
    }
}
