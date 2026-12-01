package com.abdownloadmanager.shared.downloaderinui.torrent

import com.abdownloadmanager.shared.downloaderinui.DownloadSize
import com.abdownloadmanager.shared.downloaderinui.LinkChecker
import ir.amirab.downloader.downloaditem.torrent.TorrentDownloadCredentials
import ir.amirab.downloader.downloaditem.torrent.TorrentResponseInfo
import ir.amirab.downloader.downloaditem.torrent.TorrentSessionHolder
import ir.amirab.util.flow.mapStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class TorrentLinkChecker(
    credentials: TorrentDownloadCredentials,
    private val sessionHolder: TorrentSessionHolder,
) : LinkChecker<TorrentDownloadCredentials, TorrentResponseInfo, DownloadSize.Bytes>(
    initialCredentials = credentials,
) {
    override val progressDurationMillis: Long = 15_000
    override val progressMessage: String = "Searching trackers & peers..."

    private val _suggestedName: MutableStateFlow<String?> = MutableStateFlow(
        TorrentSessionHolder.extractMagnetDisplayName(credentials.link)
    )
    override val suggestedName: StateFlow<String?> = _suggestedName.asStateFlow()

    private val _totalSize: MutableStateFlow<Long?> = MutableStateFlow(null)
    override val downloadSize: StateFlow<DownloadSize.Bytes?> = _totalSize.mapStateFlow {
        it?.let(DownloadSize::Bytes)
    }

    override fun infoUpdated(responseInfo: TorrentResponseInfo?) {
        _suggestedName.value = responseInfo?.name
            ?: TorrentSessionHolder.extractMagnetDisplayName(credentials.value.link)
        _totalSize.value = responseInfo?.totalSize
    }

    override fun isLinkValidForCheck(link: String): Boolean {
        return TorrentDownloadCredentials.isTorrentOrMagnetLink(link)
    }

    override suspend fun actualCheck(credentials: TorrentDownloadCredentials): TorrentResponseInfo {
        return sessionHolder.fetchMetadata(credentials.link)
    }
}
