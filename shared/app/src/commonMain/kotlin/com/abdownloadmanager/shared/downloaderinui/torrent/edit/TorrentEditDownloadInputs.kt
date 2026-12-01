package com.abdownloadmanager.shared.downloaderinui.torrent.edit

import com.abdownloadmanager.resources.Res
import com.abdownloadmanager.shared.downloaderinui.DownloadSize
import com.abdownloadmanager.shared.downloaderinui.LinkCheckerFactory
import com.abdownloadmanager.shared.downloaderinui.edit.DownloadConflictDetector
import com.abdownloadmanager.shared.downloaderinui.edit.EditDownloadCheckerFactory
import com.abdownloadmanager.shared.downloaderinui.edit.EditDownloadInputs
import com.abdownloadmanager.shared.downloaderinui.torrent.TorrentItemToCredentialMapper
import com.abdownloadmanager.shared.downloaderinui.torrent.TorrentLinkChecker
import com.abdownloadmanager.shared.ui.configurable.item.IntConfigurable
import com.abdownloadmanager.shared.ui.configurable.item.SpeedLimitConfigurable
import com.abdownloadmanager.shared.util.SizeAndSpeedUnitProvider
import com.abdownloadmanager.shared.util.convertPositiveSpeedToHumanReadable
import ir.amirab.downloader.downloaditem.DownloadJobExtraConfig
import ir.amirab.downloader.downloaditem.torrent.TorrentDownloadCredentials
import ir.amirab.downloader.downloaditem.torrent.TorrentDownloadItem
import ir.amirab.downloader.downloaditem.torrent.TorrentResponseInfo
import ir.amirab.util.compose.StringSource
import ir.amirab.util.compose.asStringSource
import ir.amirab.util.flow.mapTwoWayStateFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class TorrentEditDownloadInputs(
    currentDownloadItem: MutableStateFlow<TorrentDownloadItem>,
    editedDownloadItem: MutableStateFlow<TorrentDownloadItem>,
    mapper: TorrentItemToCredentialMapper,
    conflictDetector: DownloadConflictDetector,
    linkCheckerFactory: LinkCheckerFactory<TorrentDownloadCredentials, TorrentResponseInfo, DownloadSize.Bytes, TorrentLinkChecker>,
    editDownloadCheckerFactory: EditDownloadCheckerFactory<TorrentDownloadItem, TorrentDownloadCredentials, TorrentResponseInfo, DownloadSize.Bytes, TorrentLinkChecker>,
    scope: CoroutineScope,
    private val sizeAndSpeedUnitProvider: SizeAndSpeedUnitProvider,
) : EditDownloadInputs<
        TorrentDownloadItem,
        TorrentDownloadCredentials,
        TorrentResponseInfo,
        DownloadSize.Bytes,
        TorrentLinkChecker,
        TorrentItemToCredentialMapper,
        >(
    currentDownloadItem,
    editedDownloadItem,
    mapper = mapper,
    scope = scope,
    conflictDetector = conflictDetector,
    linkCheckerFactory = linkCheckerFactory,
    editDownloadCheckerFactory = editDownloadCheckerFactory,
) {
    override val downloadJobConfig: StateFlow<DownloadJobExtraConfig?> = MutableStateFlow(null)

    override val configurableList = listOf(
        SpeedLimitConfigurable(
            Res.string.download_item_settings_speed_limit.asStringSource(),
            Res.string.download_item_settings_speed_limit_description.asStringSource(),
            backedBy = editedDownloadItem.mapTwoWayStateFlow(
                map = { it.speedLimit },
                unMap = { copy(speedLimit = it) },
            ),
            describe = {
                if (it == 0L) Res.string.unlimited.asStringSource()
                else convertPositiveSpeedToHumanReadable(
                    it,
                    sizeAndSpeedUnitProvider.speedUnit.value,
                ).asStringSource()
            },
        ),
        IntConfigurable(
            "Seed Ratio (%)".asStringSource(),
            "Target upload/download ratio percentage before stopping seeding (e.g. 100 = 1.0x, 0 = skip seeding)".asStringSource(),
            backedBy = editedDownloadItem.mapTwoWayStateFlow(
                map = { (it.seedRatioLimit * 100f).toInt().coerceIn(0, 1000) },
                unMap = { copy(seedRatioLimit = it / 100f) },
            ),
            range = 0..1000,
            describe = {
                if (it == 0) "No seeding".asStringSource()
                else "${String.format("%.2f", it / 100f)}x".asStringSource()
            },
        ),
    )

    override fun applyEditedItemTo(item: TorrentDownloadItem) {
        val edited = editedDownloadItem.value
        item.link = edited.link
        item.downloadPage = edited.downloadPage
        item.folder = edited.folder
        item.name = edited.name
        item.contentLength = edited.contentLength
        item.speedLimit = edited.speedLimit
        item.infoHash = edited.infoHash
        item.selectedFileIndices = edited.selectedFileIndices
        item.seedRatioLimit = edited.seedRatioLimit
        item.seedingTimeMinutes = edited.seedingTimeMinutes
    }

    override fun downloadSizeToStringSource(downloadSize: DownloadSize.Bytes): StringSource {
        return downloadSize.asStringSource(sizeAndSpeedUnitProvider.sizeUnit.value)
    }
}
