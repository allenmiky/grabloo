package com.abdownloadmanager.shared.downloaderinui.torrent.add

import com.abdownloadmanager.resources.Res
import com.abdownloadmanager.shared.downloaderinui.DownloadSize
import com.abdownloadmanager.shared.downloaderinui.add.NewDownloadInputs
import com.abdownloadmanager.shared.downloaderinui.torrent.TorrentLinkChecker
import com.abdownloadmanager.shared.ui.configurable.item.IntConfigurable
import com.abdownloadmanager.shared.ui.configurable.item.SpeedLimitConfigurable
import com.abdownloadmanager.shared.util.SizeAndSpeedUnitProvider
import com.abdownloadmanager.shared.util.convertPositiveSpeedToHumanReadable
import com.abdownloadmanager.shared.util.perhostsettings.PerHostSettingsItem
import ir.amirab.downloader.downloaditem.DownloadJobExtraConfig
import ir.amirab.downloader.downloaditem.DownloadStatus
import ir.amirab.downloader.downloaditem.torrent.TorrentDownloadCredentials
import ir.amirab.downloader.downloaditem.torrent.TorrentDownloadItem
import ir.amirab.downloader.downloaditem.torrent.TorrentResponseInfo
import ir.amirab.util.compose.StringSource
import ir.amirab.util.compose.asStringSource
import ir.amirab.util.flow.combineStateFlows
import ir.amirab.util.flow.mapStateFlow
import ir.amirab.util.flow.mapTwoWayStateFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class TorrentNewDownloadInputs(
    downloadUiChecker: TorrentNewDownloadUIChecker,
    private val sizeAndSpeedUnitProvider: SizeAndSpeedUnitProvider,
    private val scope: CoroutineScope,
) : NewDownloadInputs<
        TorrentDownloadItem,
        TorrentDownloadCredentials,
        TorrentResponseInfo,
        DownloadSize.Bytes,
        TorrentLinkChecker,
        >(
    newDownloadUiChecker = downloadUiChecker,
) {
    private val speedLimit = MutableStateFlow(0L)
    private val seedRatioPercent = MutableStateFlow(0) // 0 -> finish immediately on 100%; 100 -> 1.00 ratio
    private val seedingTimeMinutes = MutableStateFlow(0)

    override val downloadItem: StateFlow<TorrentDownloadItem> = combineStateFlows(
        this.credentials,
        this.folder,
        this.name,
        this.downloadSize,
        this.speedLimit,
        this.seedRatioPercent,
        this.seedingTimeMinutes,
    ) { credentials, folder, name, downloadSize, speedLimit, ratioPct, seedMins ->
        TorrentDownloadItem(
            id = -1,
            folder = folder,
            name = name,
            link = credentials.link,
            contentLength = downloadSize?.bytes ?: -1L,
            dateAdded = openedTime,
            startTime = null,
            completeTime = null,
            status = DownloadStatus.Added,
            speedLimit = speedLimit,
            infoHash = credentials.infoHash,
            selectedFileIndices = credentials.selectedFileIndices,
            seedRatioLimit = ratioPct / 100f,
            seedingTimeMinutes = seedMins,
        )
    }

    override val downloadJobConfig: StateFlow<DownloadJobExtraConfig?> = MutableStateFlow(null)

    override fun applyHostSettingsToExtraConfig(extraConfig: PerHostSettingsItem) {
        extraConfig.speedLimit?.let { speedLimit.value = it }
    }

    override val configurableList = listOf(
        SpeedLimitConfigurable(
            Res.string.download_item_settings_speed_limit.asStringSource(),
            Res.string.download_item_settings_speed_limit_description.asStringSource(),
            backedBy = speedLimit,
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
            backedBy = seedRatioPercent,
            range = 0..1000,
            describe = {
                if (it == 0) "No seeding".asStringSource()
                else "${String.format("%.2f", it / 100f)}x".asStringSource()
            },
        ),
        IntConfigurable(
            "Max Seeding Time (min)".asStringSource(),
            "Stop seeding after this many minutes (0 = rely on ratio only)".asStringSource(),
            backedBy = seedingTimeMinutes,
            range = 0..10080,
            describe = {
                if (it == 0) "Ratio only".asStringSource()
                else "$it min".asStringSource()
            },
        ),
    )

    override fun downloadSizeToStringSource(downloadSize: DownloadSize.Bytes): StringSource? {
        return downloadSize.asStringSource(sizeAndSpeedUnitProvider.sizeUnit.value)
    }
}
