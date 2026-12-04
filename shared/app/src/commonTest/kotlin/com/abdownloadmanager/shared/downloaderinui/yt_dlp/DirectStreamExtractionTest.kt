package com.abdownloadmanager.shared.downloaderinui.yt_dlp

import ir.amirab.downloader.connection.Connection
import ir.amirab.downloader.connection.response.HttpResponseInfo
import ir.amirab.downloader.downloaditem.hls.HLSResponseInfo
import ir.amirab.downloader.downloaditem.yt_dlp.YtDlpCli
import ir.amirab.downloader.downloaditem.yt_dlp.YtDlpFormat
import ir.amirab.downloader.downloaditem.yt_dlp.YtDlpVideoInfo
import ir.amirab.downloader.exception.TooManyErrorException
import kotlinx.coroutines.runBlocking
import okio.Buffer
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DirectStreamExtractionTest {

    @Test
    fun testDirectStreamExtractionAndMapping() {
        val videoFormat = YtDlpFormat(
            formatId = "137",
            extension = "mp4",
            resolution = "1920x1080",
            frameRate = 30.0,
            fileSize = 150_000_000L,
            videoCodec = "avc1.640028",
            audioCodec = "none",
            note = "1080p",
            protocol = "https",
            url = "https://rr1---sn-example.googlevideo.com/videoplayback?id=123",
            httpHeaders = mapOf("User-Agent" to "Mozilla/5.0"),
        )

        val audioFormat = YtDlpFormat(
            formatId = "140",
            extension = "m4a",
            resolution = null,
            frameRate = null,
            fileSize = 10_000_000L,
            videoCodec = "none",
            audioCodec = "mp4a.40.2",
            note = "medium audio",
            protocol = "https",
            url = "https://rr1---sn-example.googlevideo.com/videoplayback?id=456",
            httpHeaders = mapOf("User-Agent" to "Mozilla/5.0"),
        )

        val videoInfo = YtDlpVideoInfo(
            title = "Test Video",
            duration = 120.0,
            fileSize = 160_000_000L,
            thumbnailUrl = "https://example.com/thumb.jpg",
            isLive = false,
            formats = listOf(videoFormat, audioFormat),
            requestedFormats = listOf(videoFormat, audioFormat),
        )

        assertTrue(videoInfo.hasDirectMediaStreams)
        assertNotNull(videoInfo.videoStream)
        assertEquals("137", videoInfo.videoStream?.formatId)
        assertEquals("https://rr1---sn-example.googlevideo.com/videoplayback?id=123", videoInfo.videoStream?.url)

        assertNotNull(videoInfo.audioStream)
        assertEquals("140", videoInfo.audioStream?.formatId)
        assertEquals("https://rr1---sn-example.googlevideo.com/videoplayback?id=456", videoInfo.audioStream?.url)

        val responseInfo = videoInfo.toResponseInfo()
        assertEquals(2, responseInfo.requestedFormats.size)
        assertEquals("137", responseInfo.requestedFormats[0].formatId)
        assertEquals("140", responseInfo.requestedFormats[1].formatId)
    }

    @Test
    fun testProgressiveSingleStream() {
        val progressiveFormat = YtDlpFormat(
            formatId = "18",
            extension = "mp4",
            resolution = "640x360",
            frameRate = 30.0,
            fileSize = 25_000_000L,
            videoCodec = "avc1.42001E",
            audioCodec = "mp4a.40.2",
            note = "360p",
            protocol = "https",
            url = "https://example.com/single_video.mp4",
            httpHeaders = mapOf("Referer" to "https://example.com"),
        )

        val videoInfo = YtDlpVideoInfo(
            title = "Single Stream Video",
            duration = 60.0,
            fileSize = 25_000_000L,
            thumbnailUrl = null,
            isLive = false,
            formats = listOf(progressiveFormat),
            requestedFormats = listOf(progressiveFormat),
            directUrl = progressiveFormat.url,
            httpHeaders = progressiveFormat.httpHeaders,
        )

        assertTrue(videoInfo.hasDirectMediaStreams)
        assertNotNull(videoInfo.videoStream)
        assertEquals("https://example.com/single_video.mp4", videoInfo.directUrl)
        assertEquals("https://example.com", videoInfo.httpHeaders["Referer"])
    }

    @Test
    fun testCmafFmp4PlaylistWithInitMapIsAccepted() {
        val m3u8 = """
            #EXTM3U
            #EXT-X-TARGETDURATION:6
            #EXT-X-VERSION:6
            #EXT-X-MEDIA-SEQUENCE:1
            #EXT-X-MAP:URI="init-f1-v1.mp4"
            #EXTINF:2.002,
            seg-1-f1-v1-x3.m4s
            #EXTINF:6.006,
            seg-2-f1-v1-x3.m4s
        """.trimIndent()
        val info = HLSResponseInfo.fromConnection(
            Connection(
                source = Buffer().writeUtf8(m3u8),
                contentLength = m3u8.length.toLong(),
                responseInfo = HttpResponseInfo(
                    statusCode = 200,
                    message = "OK",
                    requestUrl = "https://cmp-natgeo.media.dssott.com/opp/cmaf/natgeo/index-f1-v1.m3u8",
                    responseHeaders = mapOf("content-type" to "application/x-mpegURL"),
                ),
            )
        )
        assertEquals(2, info.hlsManifest.mediaSegments().size)
        assertEquals("init-f1-v1.mp4", info.hlsManifest.mediaSegments()[0].segmentMap().get().uri())
    }

    @Test
    fun testDisguisedSegmentExtensionsAreAcceptedAndNestedPlaylistsRejected() {
        val disguisedM3u8 = """
            #EXTM3U
            #EXT-X-TARGETDURATION:6
            #EXT-X-VERSION:3
            #EXTINF:6.0,
            seg-001.woff2?token=abc
            #EXTINF:6.0,
            seg-002.png
        """.trimIndent()
        val disguisedInfo = HLSResponseInfo.fromConnection(
            Connection(
                source = Buffer().writeUtf8(disguisedM3u8),
                contentLength = disguisedM3u8.length.toLong(),
                responseInfo = HttpResponseInfo(
                    statusCode = 200,
                    message = "OK",
                    requestUrl = "https://cdn.example.com/files/720p/720p.m3u8",
                    responseHeaders = mapOf("content-type" to "application/vnd.apple.mpegurl"),
                ),
            )
        )
        assertEquals(2, disguisedInfo.hlsManifest.mediaSegments().size)

        val nestedM3u8 = """
            #EXTM3U
            #EXT-X-TARGETDURATION:6
            #EXTINF:6.0,
            sub.m3u8
        """.trimIndent()
        assertFailsWith<UnsupportedOperationException> {
            HLSResponseInfo.fromConnection(
                Connection(
                    source = Buffer().writeUtf8(nestedM3u8),
                    contentLength = nestedM3u8.length.toLong(),
                    responseInfo = HttpResponseInfo(
                        statusCode = 200,
                        message = "OK",
                        requestUrl = "https://cdn.example.com/master.m3u8",
                        responseHeaders = mapOf("content-type" to "application/vnd.apple.mpegurl"),
                    ),
                )
            )
        }
    }

    @Test
    fun testHlsAudioFormatWithNullCodecIsResolvedAsAudioStream() {
        val video = YtDlpFormat(
            formatId = "8192",
            extension = "mp4",
            resolution = "1920x1080",
            frameRate = 29.97,
            fileSize = null,
            videoCodec = "avc1.640028",
            audioCodec = "none",
            note = null,
            protocol = "m3u8_native",
            url = "https://example.com/index-f1-v1.m3u8",
        )
        val audio = YtDlpFormat(
            formatId = "audio0-default",
            extension = "mp4",
            resolution = null,
            frameRate = null,
            fileSize = null,
            videoCodec = "none",
            audioCodec = null,
            note = null,
            protocol = "m3u8_native",
            url = "https://example.com/index-f1-a1.m3u8",
        )
        val info = YtDlpVideoInfo(
            title = "CMAF Video",
            duration = 60.0,
            fileSize = null,
            thumbnailUrl = null,
            isLive = false,
            requestedFormats = listOf(video, audio),
        )
        assertEquals("8192", info.videoStream?.formatId)
        assertEquals("audio0-default", info.audioStream?.formatId)
        assertTrue(audio.hasAudio)
        assertFalse(audio.hasVideo)
        assertTrue(info.hasDirectMediaStreams)
    }

    @Test
    fun testHlsMasterWithoutCodecsPairsVideoRootFormatWithDefaultAudioTrack() = runBlocking {
        val tempDir = Files.createTempDirectory("ytdlp_hls_audio_pair_test").toFile()
        try {
            val mockBin = File(tempDir, "mock-yt-dlp.sh").apply {
                writeText(
                    """
                    #!/usr/bin/env bash
                    cat <<'EOF'
                    {
                      "title": "Sample Show",
                      "duration": 1800,
                      "is_live": false,
                      "format_id": "1000",
                      "ext": "mp4",
                      "resolution": "1920x1080",
                      "width": 1920,
                      "height": 1080,
                      "vcodec": null,
                      "acodec": null,
                      "audio_ext": "none",
                      "protocol": "m3u8_native",
                      "url": "https://cdn.example.com/1080p.m3u8",
                      "formats": [
                        {"format_id":"aac-French","ext":"mp4","vcodec":"none","acodec":null,"video_ext":"none","audio_ext":"mp4","protocol":"m3u8_native","url":"https://cdn.example.com/a/0.m3u8"},
                        {"format_id":"aac-English","ext":"mp4","vcodec":"none","acodec":null,"video_ext":"none","audio_ext":"mp4","protocol":"m3u8_native","url":"https://cdn.example.com/a/1.m3u8"},
                        {"format_id":"600","ext":"mp4","resolution":"1280x720","width":1280,"height":720,"vcodec":null,"acodec":null,"audio_ext":"none","protocol":"m3u8_native","url":"https://cdn.example.com/720p.m3u8"},
                        {"format_id":"1000","ext":"mp4","resolution":"1920x1080","width":1920,"height":1080,"vcodec":null,"acodec":null,"audio_ext":"none","protocol":"m3u8_native","url":"https://cdn.example.com/1080p.m3u8"}
                      ],
                      "requested_formats": []
                    }
                    EOF
                    """.trimIndent()
                )
                setExecutable(true)
            }
            val info = YtDlpCli.fetchVideoInfo(
                binaryPath = mockBin.absolutePath,
                link = "https://net52.cc/hls/81993531.m3u8",
            )
            assertEquals("1000", info.videoStream?.formatId)
            assertEquals("aac-English", info.audioStream?.formatId)
            assertEquals("https://cdn.example.com/a/1.m3u8", info.audioStream?.url)
            assertTrue(info.hasDirectMediaStreams)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testNestedTooManyErrorExceptionUnwrapsToRootCause() {
        val root = UnsupportedOperationException("Unsupported HLS segment format 'webm'")
        val wrapped = TooManyErrorException(TooManyErrorException(root))
        assertEquals(root, wrapped.findActualDownloadErrorCause())
    }
}
