package com.abdownloadmanager.shared.downloaderinui.add

import arrow.core.identity
import com.abdownloadmanager.shared.downloaderinui.DownloadSize
import com.abdownloadmanager.shared.downloaderinui.LinkChecker
import com.abdownloadmanager.shared.downloaderinui.LinkCheckerFactory
import com.abdownloadmanager.shared.util.DownloadSystem
import ir.amirab.downloader.connection.IResponseInfo
import ir.amirab.downloader.downloaditem.IDownloadCredentials
import ir.amirab.downloader.utils.FileNameUtil
import ir.amirab.util.flow.onEachLatest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlin.time.Duration.Companion.milliseconds

abstract class NewDownloadUiChecker<
        TCredentials : IDownloadCredentials,
        TResponseInfoType : IResponseInfo,
        TDownloadSize : DownloadSize,
        TLinkChecker : LinkChecker<TCredentials, TResponseInfoType, TDownloadSize>,
        >(
    initialCredentials: TCredentials,
    linkCheckerFactory: LinkCheckerFactory<TCredentials, TResponseInfoType, TDownloadSize, TLinkChecker>,
    initialFolder: String,
    initialName: String = "",
    downloadSystem: DownloadSystem,
    scope: CoroutineScope,
) {
    val credentials = MutableStateFlow(initialCredentials)
    val name = MutableStateFlow(initialName)
    val folder = MutableStateFlow(initialFolder)
    private var trackedLink = initialCredentials.link
    private var userEditedName = false

    fun setUserEditedName(newName: String) {
        userEditedName = newName.isNotBlank()
        name.update { newName }
    }

    protected val linkChecker = linkCheckerFactory.createLinkChecker(credentials.value)
    protected val newDownloadChecker = NewDownloadChecker(
        linkChecker = linkChecker,
        initialName = name.value,
        initialFolder = folder.value,
        downloadSystem = downloadSystem,
        parentScope = scope,
    )
    val downloadSize: StateFlow<TDownloadSize?> = linkChecker.downloadSize

    val gettingResponseInfo = linkChecker.isLoading
    val linkCheckProgress = linkChecker.progress
    val responseResult = linkChecker.responseResult
    val responseInfo = linkChecker.responseInfo
    val lastErrorReason = responseResult.map { result ->
        result
            ?.fold(
                onSuccess = { it.unsuccessFullException },
                onFailure = ::identity
            )
            ?.let(downloadSystem.errorMapperRegistry::getReason)

    }.stateIn(scope, started = SharingStarted.Eagerly, null)

    val canAddToDownloadResult = newDownloadChecker.canAddResult
    /**
     * [NewDownloadChecker.validate] does not wait for the link check, so without this the add button
     * can be pressed while the name and size are still unknown, producing a zero length item with
     * a fallback name. the item is re-validated once the check finishes, so gating here is enough.
     */
    val canAdd = combine(newDownloadChecker.canAdd, linkChecker.isLoading) { canAdd, isLoading ->
        canAdd && !isLoading
    }.stateIn(scope, SharingStarted.Eagerly, false)
    val isDuplicate = newDownloadChecker.isDuplicate

    private val refreshResponseInfoImmediately = MutableSharedFlow<Unit>(
        replay = 1,
        onBufferOverflow = BufferOverflow.DROP_LATEST
    )
    private val scheduleRefreshResponseInfo = MutableSharedFlow<Unit>(
        replay = 1,
        onBufferOverflow = BufferOverflow.DROP_LATEST
    )
    private val scheduleRecheckAddToDownloadIsPossible = MutableSharedFlow<Unit>(
        replay = 1,
        onBufferOverflow = BufferOverflow.DROP_LATEST
    )

    fun refresh() {
        refreshResponseInfoImmediately.tryEmit(Unit)
    }

    private fun scheduleRefresh(
        alsoRecheckLink: Boolean
    ) {
        if (alsoRecheckLink) {
            scheduleRefreshResponseInfo.tryEmit(Unit)
        }
        scheduleRecheckAddToDownloadIsPossible.tryEmit(Unit)
    }

    init {
        merge(
            scheduleRefreshResponseInfo.debounce(500.milliseconds),
            refreshResponseInfoImmediately
        ).onEachLatest {
            linkChecker.check()
        }.launchIn(scope)
        merge(
            scheduleRecheckAddToDownloadIsPossible,
//            ...
        ).onEachLatest {
            newDownloadChecker.check()
        }.launchIn(scope)



        linkChecker.suggestedName
            .onEach { suggested ->
                if (suggested.isNullOrBlank()) return@onEach
                this.name.update { current ->
                    resolveSuggestedNameUpdate(
                        current = current,
                        suggested = suggested,
                        userEdited = userEditedName,
                    )
                }
            }.launchIn(scope)


        credentials.onEach { credentials ->
            if (credentials.link != trackedLink) {
                trackedLink = credentials.link
                if (!userEditedName) {
                    this.name.update { "" }
                }
            }
            linkChecker.credentials.update { credentials }
            scheduleRefresh(alsoRecheckLink = true)
        }.launchIn(scope)
        name.onEach { name ->
            if (newDownloadChecker.name.value != name) {
                newDownloadChecker.name.update { name }
                scheduleRefresh(alsoRecheckLink = false)
            }
        }.launchIn(scope)
        folder.onEach { folder ->
            if (newDownloadChecker.folder.value != folder) {
                newDownloadChecker.folder.update { folder }
                scheduleRefresh(alsoRecheckLink = false)
            }
        }.launchIn(scope)
    }
}

internal fun resolveSuggestedNameUpdate(
    current: String,
    suggested: String,
    userEdited: Boolean,
): String {
    if (suggested.isBlank()) return current
    if (userEdited && current.isNotBlank()) return current
    if (current.isBlank()) return suggested

    val currentGeneric = FileNameUtil.isGenericMediaName(current)
    val suggestedGeneric = FileNameUtil.isGenericMediaName(suggested)
    if (currentGeneric) {
        if (!suggestedGeneric) return suggested
        val currentExt = FileNameUtil.getExtensionOrNull(current)
        val suggestedExt = FileNameUtil.getExtensionOrNull(suggested)
        if (currentExt == null && suggestedExt != null) return suggested
        return current
    }

    val currentExt = FileNameUtil.getExtensionOrNull(current)
    val suggestedExt = FileNameUtil.getExtensionOrNull(suggested)
    val hasValidCurrentExt = isLikelyFileExtension(currentExt)
    val hasValidSuggestedExt = isLikelyFileExtension(suggestedExt)
    if (!hasValidCurrentExt && hasValidSuggestedExt) {
        return "$current.$suggestedExt"
    }
    return current
}

private fun isLikelyFileExtension(ext: String?): Boolean {
    return ext != null &&
        ext.length in 2..5 &&
        ext.all { it.isLetterOrDigit() } &&
        !ext.all { it.isDigit() }
}
