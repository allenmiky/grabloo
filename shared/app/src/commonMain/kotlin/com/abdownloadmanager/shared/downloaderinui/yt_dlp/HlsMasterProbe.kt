package com.abdownloadmanager.shared.downloaderinui.yt_dlp

import io.lindstrom.m3u8.model.MediaType
import io.lindstrom.m3u8.parser.MasterPlaylistParser
import io.lindstrom.m3u8.parser.ParsingMode
import ir.amirab.downloader.downloaditem.yt_dlp.YtDlpFormat
import ir.amirab.util.HttpUrlUtils

data class HlsMasterProbeResult(
    val formats: List<YtDlpFormat>,
    val variantUrls: List<String>,
)

/**
 * Parses an HLS master playlist directly into synthetic [YtDlpFormat] options so
 * protected/CDN playlists (which require browser Referer/Cookie headers or disguise
 * segment extensions like .woff2) still expose full quality + Audio Only choices.
 */
object HlsMasterProbe {
    private val audioCodecPrefixes = listOf("mp4a", "aac", "opus", "vorbis", "ec-3", "eac3", "ac-3", "ac3", "mp3", "flac")
    private val videoCodecPrefixes = listOf("avc1", "h264", "hev1", "hvc1", "vp8", "vp9", "vp09", "av01", "avs")

    fun parseMasterPlaylist(masterUrl: String, playlistText: String): HlsMasterProbeResult? {
        if (!playlistText.contains("#EXT-X-STREAM-INF", ignoreCase = true)) {
            return null
        }
        val playlist = runCatching {
            MasterPlaylistParser(ParsingMode.LENIENT).readPlaylist(playlistText)
        }.getOrNull() ?: return null

        val variants = playlist.variants()
        if (variants.isEmpty()) {
            return null
        }

        val hasAudioRendition = playlist.alternativeRenditions().any { it.type() == MediaType.AUDIO }
        val baseHttpUrl = runCatching { HttpUrlUtils.createURL(masterUrl) }.getOrNull()
        val formats = mutableListOf<YtDlpFormat>()
        val resolvedUrls = linkedSetOf<String>()

        variants.forEachIndexed { index, variant ->
            val resolvedUri = resolveUri(baseHttpUrl, variant.uri())
            if (resolvedUri != null) {
                resolvedUrls.add(resolvedUri)
            }
            val res = variant.resolution().orElse(null)
            val width = res?.width() ?: 0
            val height = res?.height() ?: 0
            if (height <= 0) return@forEachIndexed

            val codecs = variant.codecs().map { it.trim() }
            val vCodec = codecs.firstOrNull { c ->
                videoCodecPrefixes.any { c.lowercase().startsWith(it) }
            }
            val aCodec = codecs.firstOrNull { c ->
                audioCodecPrefixes.any { c.lowercase().startsWith(it) }
            }
            val effectiveAudioCodec = aCodec ?: if (!hasAudioRendition) "mp4a.40.2" else "none"

            formats.add(
                YtDlpFormat(
                    formatId = "hls-$index",
                    extension = "mp4",
                    resolution = "${width}x${height}",
                    frameRate = variant.frameRate().orElse(null),
                    fileSize = null,
                    videoCodec = vCodec,
                    audioCodec = effectiveAudioCodec,
                    note = "${height}p",
                    explicitHeight = height,
                    explicitWidth = width,
                    protocol = "m3u8_native",
                    bitrate = variant.bandwidth() / 1000L,
                    url = resolvedUri ?: variant.uri(),
                )
            )
        }

        playlist.alternativeRenditions()
            .filter { it.type() == MediaType.AUDIO }
            .forEachIndexed { index, audio ->
                val rawUri = audio.uri().orElse(null)?.takeIf { it.isNotBlank() }
                val resolvedUri = rawUri?.let { resolveUri(baseHttpUrl, it) ?: it }
                if (resolvedUri != null) {
                    resolvedUrls.add(resolvedUri)
                }
                formats.add(
                    YtDlpFormat(
                        formatId = "hls-audio-$index",
                        extension = "m4a",
                        resolution = null,
                        frameRate = null,
                        fileSize = null,
                        videoCodec = "none",
                        audioCodec = "mp4a.40.2",
                        note = audio.name().ifBlank { "audio" },
                        protocol = "m3u8_native",
                        url = resolvedUri,
                    )
                )
            }

        if (formats.none { it.hasVideo && it.height > 0 }) {
            return null
        }

        return HlsMasterProbeResult(
            formats = formats,
            variantUrls = resolvedUrls.toList(),
        )
    }

    private fun resolveUri(base: okhttp3.HttpUrl?, rawUri: String): String? {
        if (HttpUrlUtils.isValidUrl(rawUri)) return rawUri
        return base?.resolve(rawUri)?.toString()
    }
}
