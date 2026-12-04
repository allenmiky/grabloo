package ir.amirab.downloader.downloaditem.hls

import io.lindstrom.m3u8.model.MediaPlaylist
import io.lindstrom.m3u8.parser.MediaPlaylistParser
import io.lindstrom.m3u8.parser.ParsingMode
import ir.amirab.downloader.connection.Connection
import ir.amirab.downloader.connection.IResponseInfo
import ir.amirab.downloader.connection.response.HttpResponseInfo
import ir.amirab.downloader.connection.response.expectSuccess
import ir.amirab.downloader.utils.FileNameUtil
import ir.amirab.util.HttpUrlUtils
import okio.buffer
import java.io.IOException

data class HLSResponseInfo(
    val httpResponseInfo: HttpResponseInfo,
    val hlsManifest: MediaPlaylist,
    val segmentEncryptions: List<HlsSegmentEncryption?> = emptyList(),
) : IResponseInfo {
    val name: String?
        get() = httpResponseInfo.fileName
    val duration = hlsManifest.mediaSegments()
        .sumOf { it.duration() }
        .takeIf { it > 0 }

    override val isSuccessFul: Boolean
        get() = httpResponseInfo.isSuccessFul
    override val requiresAuth: Boolean
        get() = httpResponseInfo.requireBasicAuth
    override val requireBasicAuth: Boolean
        get() = httpResponseInfo.requireBasicAuth
    override val isWebPage: Boolean
        get() = httpResponseInfo.isWebPage
    override val resumeSupport: Boolean
        get() = true
    override val unsuccessFullException: Throwable?
        get() = httpResponseInfo.unsuccessFullException

    companion object {
        fun fromConnection(connection: Connection<HttpResponseInfo>): HLSResponseInfo {
            expectSuccess(connection)
            val data = connection.source.buffer().use { it.readUtf8() }
            val playlist = try {
                parseHLSAsMediaPlaylist(data)
            } catch (e: Exception) {
                throw BadHLSResponseException("can't parse HLS playlist", e)
            }
            val mediaSegments = playlist.mediaSegments()
            if (mediaSegments.isEmpty()) {
                throw UnsupportedOperationException(
                    "playlist has no segments"
                )
            }
            val firstSegmentExtension = HttpUrlUtils
                .createURL(connection.responseInfo.requestUrl)
                .resolve(mediaSegments[0].uri())?.toString()
                ?.let(HttpUrlUtils::extractNameFromLink)
                ?.let(FileNameUtil::getExtensionOrNull)
                ?.lowercase()
            // Streaming CDNs commonly disguise raw MPEG-TS/fMP4 chunks under non-media extensions
            // such as .woff2, .png, or .js (or no extension) to bypass asset filters; only reject
            // nested playlist URLs inside segment entries.
            if (firstSegmentExtension in UNSUPPORTED_NESTED_PLAYLIST_EXTENSIONS) {
                throw UnsupportedOperationException(
                    "Unsupported HLS segment format '$firstSegmentExtension'"
                )
            }
            val usesByteRange = mediaSegments.any {
                it.byteRange().isPresent || it.segmentMap().orElse(null)?.byteRange()?.isPresent == true
            }
            if (usesByteRange) {
                throw UnsupportedOperationException(
                    "Byte-range HLS segments are not supported yet"
                )
            }
            val segmentEncryptions = resolveEffectiveSegmentEncryptions(
                playlist = playlist,
                playlistUrl = connection.responseInfo.requestUrl,
            )
            return HLSResponseInfo(
                httpResponseInfo = connection.responseInfo,
                hlsManifest = playlist,
                segmentEncryptions = segmentEncryptions,
            )
        }

        private fun parseHLSAsMediaPlaylist(data: String): MediaPlaylist {
            val playlistParser = MediaPlaylistParser(ParsingMode.LENIENT)
            return playlistParser.readPlaylist(data)
        }

        private val UNSUPPORTED_NESTED_PLAYLIST_EXTENSIONS = setOf(
            "m3u8", "m3u", "mpd"
        )

        private val HALS_POSSIBLE_HEADERS = listOf(
            "application/x-mpegurl",
            "application/vnd.apple.mpegurl",
        )

        /**
         * if no hls content-size received we check this
         */
        private const val MAXIMUM_ALLOWED_SIZE = 2 * 1024 * 1024 // 2MiB
        private fun expectSuccess(connection: Connection<HttpResponseInfo>) {
            connection.responseInfo.expectSuccess()
            val hlsPossibleHeaders = HALS_POSSIBLE_HEADERS
            val contentType = connection.responseInfo.responseHeaders["content-type"]
            var error: String? = null
            if (contentType == null) {
                error = "no content type is provided"
            } else {
                val isHLSContentType = hlsPossibleHeaders.any { it.startsWith(contentType, ignoreCase = true) }
                if (!isHLSContentType) {
                    error = "content type is not hls compatible: $contentType"
                }
            }
            if (error != null) {
                val contentLength = connection.responseInfo.contentLength
                if (contentLength == null) {
                    error += ", and content length is unknown"
                } else {
                    if (contentLength > MAXIMUM_ALLOWED_SIZE) {
                        error += ", and returned content length is too big for hls playlist"
                    } else {
                        error = null
                    }
                }
            }
            if (error != null) {
                throw BadHLSResponseException(error)
            }
        }
    }
}

class BadHLSResponseException(
    message: String, cause: Throwable? = null
) : IOException(message, cause)
