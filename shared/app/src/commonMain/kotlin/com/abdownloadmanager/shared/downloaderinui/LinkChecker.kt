package com.abdownloadmanager.shared.downloaderinui

import ir.amirab.downloader.connection.IResponseInfo
import ir.amirab.downloader.downloaditem.IDownloadCredentials
import ir.amirab.util.HttpUrlUtils
import ir.amirab.util.flow.mapStateFlow
import ir.amirab.util.logger.appLogger
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class LinkCheckProgress(
    val fraction: Float?,
    val message: String?,
)

abstract class LinkChecker<
        Credentials : IDownloadCredentials,
        ResponseInfo : IResponseInfo,
        TDownloadSize : DownloadSize,
        >(
    initialCredentials: Credentials
) {
    //input
    val credentials = MutableStateFlow(initialCredentials)

    abstract val suggestedName: StateFlow<String?>
    abstract val downloadSize: StateFlow<TDownloadSize?>

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()
    private val _progress = MutableStateFlow<LinkCheckProgress?>(null)
    val progress = _progress.asStateFlow()

    protected open val progressDurationMillis: Long = 5_000
    protected open val progressMessage: String = "Checking link..."
    private val _responseResult = MutableStateFlow<Result<ResponseInfo>?>(null)
    val responseResult = _responseResult.asStateFlow()
    val responseInfo = _responseResult.mapStateFlow {
        it?.getOrNull()
    }

    private val _isValid = MutableStateFlow(false)
    private val isValid = _isValid.asStateFlow()

    abstract fun infoUpdated(responseInfo: ResponseInfo?)
    abstract suspend fun actualCheck(credentials: Credentials): ResponseInfo
    fun isValidCredentials(credentials: Credentials): Boolean {
        return runCatching {
            credentials.validateCredentials()
            true
        }.getOrElse { false }
    }

    private fun setResult(responseResult: Result<ResponseInfo>?) {
        _responseResult.update { responseResult }
        // update only on success
        infoUpdated(responseResult?.getOrNull())
        validate()
    }

    private fun validate() {
        val isValid = isValidCredentials(this.credentials.value)
        _isValid.update { isValid }
    }

    protected open fun isLinkValidForCheck(link: String): Boolean = HttpUrlUtils.isValidUrl(link)

    suspend fun check() {
        val downloadCredentials = credentials.value
        val link = downloadCredentials.link
        val isValidUrl = isLinkValidForCheck(link)
        setResult(null)
        if (link.isBlank() || !isValidUrl) {
            return
        }
        _isLoading.update { true }
        _progress.value = LinkCheckProgress(0f, progressMessage)
        val result = coroutineScope {
            val ticker = launch {
                val start = System.currentTimeMillis()
                while (isActive) {
                    val elapsed = System.currentTimeMillis() - start
                    val fraction = (elapsed.toFloat() / progressDurationMillis).coerceAtMost(0.9f)
                    _progress.value = LinkCheckProgress(fraction, progressMessage)
                    delay(150)
                }
            }
            try {
                runCatching { actualCheck(downloadCredentials) }
            } finally {
                ticker.cancel()
            }
        }
        _progress.value = if (result.isSuccess) {
            LinkCheckProgress(1f, "Ready")
        } else {
            LinkCheckProgress(null, null)
        }
        _isLoading.update { false }
        result.exceptionOrNull()?.let { e ->
            // a failed check only shows a fallback name in the popup, so without this line the
            // real reason (bot check, timeout, missing binary) never reaches the log
            appLogger.e("Link check failed for $link", e)
        }
        setResult(result)
    }
}
