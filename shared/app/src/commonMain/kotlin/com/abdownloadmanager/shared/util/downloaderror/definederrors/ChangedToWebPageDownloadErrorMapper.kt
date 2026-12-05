package com.abdownloadmanager.shared.util.downloaderror.definederrors

import com.abdownloadmanager.resources.Res
import com.abdownloadmanager.shared.util.SizeAndSpeedUnitProvider
import com.abdownloadmanager.shared.util.convertPositiveSizeToHumanReadable
import com.abdownloadmanager.shared.util.downloaderror.DownloadErrorMapper
import com.abdownloadmanager.shared.util.downloaderror.DownloadErrorMapper.Companion.createErrorReason
import com.abdownloadmanager.shared.util.downloaderror.DownloadErrorReason
import ir.amirab.downloader.exception.FileChangedException
import ir.amirab.util.compose.asStringSource
import ir.amirab.util.compose.asStringSourceWithARgs

object ChangedToWebPageDownloadErrorMapper : DownloadErrorMapper {
    override fun accept(throwable: Throwable): Boolean {
        return throwable is FileChangedException.GotAWebPage
    }

    override fun getReason(throwable: Throwable): DownloadErrorReason {
        val baseDescription = Res.string.download_error_reason_changed_web_description.asStringSource().getString()
        // Surface the failing URL/status/content-type so the cause (expired CDN link,
        // proxy/IP mismatch, captcha redirect) is visible without guessing.
        val details = (throwable as? FileChangedException.GotAWebPage)
            ?.message
            ?.takeIf { it.isNotBlank() }
        return createErrorReason(
            title = Res.string.download_error_reason_changed_web_title.asStringSource().getString(),
            description = if (details != null) "$baseDescription\n\n$details" else baseDescription,
            suggestion = Res.string.download_error_reason_changed_web_suggestion.asStringSource().getString(),
            throwable = throwable,
        )
    }
}
