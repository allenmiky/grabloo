package com.abdownloadmanager.shared.downloaderinui.yt_dlp

import ir.amirab.downloader.downloaditem.yt_dlp.YtDlpFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HlsMasterProbeTest {

    @Test
    fun parsesCodeclessMasterPlaylistIntoQualitiesAudioAndResolvedVariantUrls() {
        val m3u8 = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=854x480
            /files/81993531/480p/480p.m3u8?in=tok1
            #EXT-X-STREAM-INF:BANDWIDTH=2000000,RESOLUTION=1280x720
            https://makhi3.top/s27/files/81993531/720p/720p.m3u8?in=tok2
            #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080
            1080p/1080p.m3u8?in=tok3
        """.trimIndent()

        val result = HlsMasterProbe.parseMasterPlaylist("https://net52.cc/hls/81993531.m3u8?in=root", m3u8)
        assertNotNull(result)
        assertEquals(
            listOf(
                "https://net52.cc/files/81993531/480p/480p.m3u8?in=tok1",
                "https://makhi3.top/s27/files/81993531/720p/720p.m3u8?in=tok2",
                "https://net52.cc/hls/1080p/1080p.m3u8?in=tok3",
            ),
            result.variantUrls,
        )

        val options = VideoQualityOptions.getAvailableQualities(result.formats)
        val ids = options.map { it.id }
        assertTrue(ids.contains("1080p"))
        assertTrue(ids.contains("720p"))
        assertTrue(ids.contains("480p"))
    }

    @Test
    fun includesAudioOptionWhenAudioRenditionExists() {
        val m3u8 = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aac",NAME="Main",DEFAULT=YES,URI="audio.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=2000000,RESOLUTION=1280x720,AUDIO="aac"
            720p.m3u8
        """.trimIndent()
        val result = HlsMasterProbe.parseMasterPlaylist("https://net52.cc/hls/master.m3u8", m3u8)
        assertNotNull(result)
        val ids = VideoQualityOptions.getAvailableQualities(result.formats).map { it.id }
        assertTrue(ids.contains("720p"))
        assertTrue(ids.contains(VideoQualityOptions.AUDIO_ONLY.id))
    }

    @Test
    fun mediaPlaylistReturnsNullFromMasterProbe() {
        val media = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXTINF:6.0,
            seg1.woff2
        """.trimIndent()
        assertNull(HlsMasterProbe.parseMasterPlaylist("https://net52.cc/720p.m3u8", media))
    }

    @Test
    fun nullVideoCodecWithPositiveHeightCountsAsVideoFormat() {
        val hlsVariant = YtDlpFormat(
            formatId = "hls-0",
            extension = "mp4",
            resolution = "1280x720",
            frameRate = null,
            fileSize = null,
            videoCodec = null,
            audioCodec = null,
            note = null,
            protocol = "m3u8_native",
        )
        val audioOnly = YtDlpFormat(
            formatId = "audio-0",
            extension = "m4a",
            resolution = null,
            frameRate = null,
            fileSize = null,
            videoCodec = "none",
            audioCodec = null,
            note = null,
            protocol = "m3u8_native",
        )
        assertTrue(hlsVariant.hasVideo)
        assertFalse(audioOnly.hasVideo)
    }
}
