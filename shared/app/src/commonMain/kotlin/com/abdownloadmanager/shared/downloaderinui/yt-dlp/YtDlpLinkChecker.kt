package com.abdownloadmanager.shared.downloaderinui.yt_dlp

import com.abdownloadmanager.shared.downloaderinui.DownloadSize
import com.abdownloadmanager.shared.downloaderinui.LinkChecker
import com.abdownloadmanager.shared.util.FilenameFixer
import ir.amirab.downloader.downloaditem.yt_dlp.YtDlpCli
import ir.amirab.downloader.downloaditem.yt_dlp.YtDlpDownloadCredentials
import ir.amirab.downloader.downloaditem.yt_dlp.YtDlpFormat
import ir.amirab.downloader.downloaditem.yt_dlp.toYtDlpProxyUrl
import ir.amirab.downloader.utils.FileNameUtil
import ir.amirab.util.HttpUrlUtils
import ir.amirab.util.binarymanager.Binaries
import ir.amirab.util.flow.mapStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

class YtDlpLinkChecker(
    initialCredentials: YtDlpDownloadCredentials,
    private val binDir: File,
) : LinkChecker<YtDlpDownloadCredentials, YtDlpResponseInfo, DownloadSize.Bytes>(
    initialCredentials = initialCredentials
) {
    private val _suggestedName = MutableStateFlow<String?>(null)
    override val suggestedName: StateFlow<String?> = _suggestedName.asStateFlow()

    private val _contentLength = MutableStateFlow<Long?>(null)
    override val downloadSize: StateFlow<DownloadSize.Bytes?> = _contentLength.mapStateFlow { bytes ->
        bytes?.let(DownloadSize::Bytes)
    }

    override fun infoUpdated(responseInfo: YtDlpResponseInfo?) {
        val rawTitle = responseInfo?.title
            ?.trim()
            ?.takeIf { it.isNotBlank() && !FileNameUtil.isGenericMediaName(it) }
        val credTitle = credentials.value.title
            ?.trim()
            ?.takeIf { it.isNotBlank() && !FileNameUtil.isGenericMediaName(it) }
        val preferredBase = rawTitle ?: credTitle
        val fixedName = when {
            preferredBase != null && responseInfo != null -> {
                ensureMediaExtension(FilenameFixer.fix(preferredBase), responseInfo)
            }
            credTitle != null -> {
                FilenameFixer.fix(credTitle)
            }
            else -> {
                HttpUrlUtils.extractNameFromLink(credentials.value.link)?.let(FilenameFixer::fix)
            }
        }
        _suggestedName.value = fixedName
        _contentLength.value = responseInfo?.fileSize?.takeIf { it > 0 }
    }

    private fun ensureMediaExtension(fixed: String, responseInfo: YtDlpResponseInfo): String {
        val isAudioOnly = credentials.value.selectedQualityId == VideoQualityOptions.AUDIO_ONLY.id
            || credentials.value.selectedFormatId == VideoQualityOptions.AUDIO_ONLY.formatSelector
        val ext = if (isAudioOnly) {
            responseInfo.requestedFormats.firstOrNull { it.hasAudio && !it.hasVideo }?.extension
                ?: responseInfo.formats.firstOrNull { it.hasAudio && !it.hasVideo }?.extension
                ?: "m4a"
        } else {
            responseInfo.requestedFormats.firstOrNull { it.hasVideo }?.extension
                ?: responseInfo.formats.firstOrNull { it.hasVideo }?.extension
                ?: "mp4"
        }
        val currentExt = fixed.substringAfterLast('.', "").lowercase()
        return if (currentExt in MEDIA_EXTENSIONS) {
            fixed
        } else {
            "$fixed.$ext"
        }
    }

    override suspend fun actualCheck(credentials: YtDlpDownloadCredentials): YtDlpResponseInfo {
        return YtDlpCli.fetchVideoInfo(
            binaryPath = Binaries.getYtDlpPath(binDir),
            link = credentials.link,
            formatSelector = credentials.selectedFormatId,
            ytCookies = credentials.ytCookies,
            headers = credentials.headers.withUserAgent(credentials.userAgent),
            proxy = credentials.browserProxy?.toYtDlpProxyUrl(),
        ).toResponseInfo()
    }

    suspend fun fetchFormats(): List<YtDlpFormat> {
        return YtDlpCli.fetchFormats(
            binaryPath = Binaries.getYtDlpPath(binDir),
            link = credentials.value.link,
            ytCookies = credentials.value.ytCookies,
            headers = credentials.value.headers.withUserAgent(credentials.value.userAgent),
            proxy = credentials.value.browserProxy?.toYtDlpProxyUrl(),
        )
    }

    private fun Map<String, String>?.withUserAgent(userAgent: String?): Map<String, String>? {
        val merged = orEmpty().toMutableMap()
        if (!userAgent.isNullOrBlank()) {
            merged.keys.filter { it.equals("user-agent", ignoreCase = true) }.forEach(merged::remove)
            merged["User-Agent"] = userAgent
        }
        return merged.takeIf { it.isNotEmpty() }
    }

    private companion object {
        val MEDIA_EXTENSIONS = setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "m4a", "mp3", "opus")
    }
}
