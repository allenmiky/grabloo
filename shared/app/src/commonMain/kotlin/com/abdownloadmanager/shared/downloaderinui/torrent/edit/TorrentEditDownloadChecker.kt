package com.abdownloadmanager.shared.downloaderinui.torrent.edit

import com.abdownloadmanager.shared.downloaderinui.DownloadSize
import com.abdownloadmanager.shared.downloaderinui.edit.CanEditDownloadResult
import com.abdownloadmanager.shared.downloaderinui.edit.DownloadConflictDetector
import com.abdownloadmanager.shared.downloaderinui.edit.EditDownloadChecker
import com.abdownloadmanager.shared.downloaderinui.torrent.TorrentLinkChecker
import ir.amirab.downloader.downloaditem.torrent.TorrentDownloadCredentials
import ir.amirab.downloader.downloaditem.torrent.TorrentDownloadItem
import ir.amirab.downloader.downloaditem.torrent.TorrentResponseInfo
import ir.amirab.util.FileNameValidator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

class TorrentEditDownloadChecker(
    currentDownloadItem: MutableStateFlow<TorrentDownloadItem>,
    editedDownloadItem: MutableStateFlow<TorrentDownloadItem>,
    linkChecker: TorrentLinkChecker,
    conflictDetector: DownloadConflictDetector,
    scope: CoroutineScope,
) : EditDownloadChecker<TorrentDownloadItem, TorrentDownloadCredentials, TorrentResponseInfo, DownloadSize.Bytes, TorrentLinkChecker>(
    currentDownloadItem = currentDownloadItem,
    editedDownloadItem = editedDownloadItem,
    linkChecker = linkChecker,
    conflictDetector = conflictDetector,
    scope = scope,
) {
    init {
        editedDownloadItem
            .onEach {
                _canEditResult.value = CanEditDownloadResult.Waiting
            }.launchIn(scope)
    }

    override fun check() {
        _canEditResult.value = CanEditDownloadResult.Waiting
        val current = currentDownloadItem.value
        val edited = editedDownloadItem.value
        _canEditResult.value = when {
            current == edited -> CanEditDownloadResult.NothingChanged
            !TorrentDownloadCredentials.isTorrentOrMagnetLink(edited.link) -> CanEditDownloadResult.InvalidURL
            edited.name != current.name && !FileNameValidator.isValidFileName(edited.name) ->
                CanEditDownloadResult.InvalidFileName
            edited.name != current.name && conflictDetector.checkAlreadyExists(current, edited) ->
                CanEditDownloadResult.FileNameAlreadyExists
            else -> CanEditDownloadResult.CanEdit(emptyList())
        }
    }
}
