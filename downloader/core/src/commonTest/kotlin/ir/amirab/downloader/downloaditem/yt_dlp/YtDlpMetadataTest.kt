package ir.amirab.downloader.downloaditem.yt_dlp

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YtDlpMetadataTest {
    @Test
    fun genericHtmlPlayerPageIsNotTreatedAsMedia() {
        val htmlFormat = YtDlpFormat(
            formatId = "0",
            extension = "html",
            resolution = null,
            frameRate = null,
            fileSize = null,
            videoCodec = null,
            audioCodec = null,
            note = null,
            protocol = "https",
            url = "https://player.bilibili.com/player.html?bvid=BV1ke411f74t",
        )
        val info = YtDlpVideoInfo(
            title = "page",
            duration = null,
            fileSize = null,
            thumbnailUrl = null,
            isLive = false,
            formats = emptyList(),
            requestedFormats = listOf(htmlFormat),
            directUrl = htmlFormat.url,
        )

        assertFalse(info.hasDirectMediaStreams)
        assertNull(info.videoStream)
        assertNull(info.audioStream)
    }

    @Test
    fun normalProgressiveFormatIsTreatedAsMedia() {
        val video = YtDlpFormat(
            formatId = "30080",
            extension = "mp4",
            resolution = "1920x1080",
            frameRate = 30.0,
            fileSize = 90_000_000L,
            videoCodec = "avc1.640028",
            audioCodec = "none",
            note = null,
            protocol = "https",
            url = "https://upos.example/video.m4s",
        )
        val audio = YtDlpFormat(
            formatId = "30280",
            extension = "m4a",
            resolution = null,
            frameRate = null,
            fileSize = 4_000_000L,
            videoCodec = null,
            audioCodec = "mp4a.40.2",
            note = null,
            protocol = "https",
            url = "https://upos.example/audio.m4s",
        )
        val info = YtDlpVideoInfo(
            title = "video",
            duration = 60.0,
            fileSize = 94_000_000L,
            thumbnailUrl = null,
            isLive = false,
            formats = listOf(video, audio),
            requestedFormats = listOf(video, audio),
        )

        assertTrue(info.hasDirectMediaStreams)
        assertEquals(video, info.videoStream)
        assertEquals(audio, info.audioStream)
    }
}
