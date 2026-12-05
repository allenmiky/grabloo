package ir.amirab.downloader.downloaditem.yt_dlp

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class YtDlpStreamHeadersTest {
    @Test
    fun sendsOnlyCookiesMatchingTheCdnHostAndPath() {
        val cookies = listOf(
            ".bilivideo.com\tTRUE\t/video\tTRUE\t0\tSESSDATA\tcdn-session",
            ".bilibili.com\tTRUE\t/\tFALSE\t0\tpage_session\tpage-value",
            ".bilivideo.com\tTRUE\t/private\tFALSE\t0\twrong_path\tignored",
            ".other.example\tTRUE\t/\tFALSE\t0\tother\tignored",
        ).joinToString("\n")

        val headers = YtDlpStreamHeaders.forHttpStream(
            streamUrl = "https://upos-sz-mirror.bilivideo.com/video/chunk.m4s",
            pageUrl = "https://www.bilibili.com/video/BV123",
            formatHeaders = emptyMap(),
            pageHeaders = mapOf("Cookie" to "page_session=stale", "Host" to "www.bilibili.com"),
            ytCookies = cookies,
        )

        assertEquals("SESSDATA=cdn-session", headers["Cookie"])
        assertEquals("https://www.bilibili.com/video/BV123", headers["Referer"])
        assertFalse(headers.keys.any { it.equals("Host", ignoreCase = true) })
    }

    @Test
    fun appliesSecureAndExpiryRules() {
        val cookies = listOf(
            ".bilivideo.com\tTRUE\t/\tTRUE\t0\tsecure_cookie\tkept",
            ".bilivideo.com\tTRUE\t/\tFALSE\t1\texpired_cookie\tdropped",
        ).joinToString("\n")

        val headers = YtDlpStreamHeaders.forHttpStream(
            streamUrl = "http://upos.bilivideo.com/file.m4s",
            pageUrl = "https://www.bilibili.com/video/BV123",
            formatHeaders = emptyMap(),
            pageHeaders = null,
            ytCookies = cookies,
        )

        assertEquals(null, headers["Cookie"])
    }

    @Test
    fun keepsPageCookieOnlyWhenStreamUsesTheSameHost() {
        val headers = YtDlpStreamHeaders.forHttpStream(
            streamUrl = "https://www.bilibili.com/video/file.mp4",
            pageUrl = "https://www.bilibili.com/video/BV123",
            formatHeaders = emptyMap(),
            pageHeaders = mapOf("Cookie" to "SESSDATA=browser-value"),
            ytCookies = null,
        )

        assertEquals("SESSDATA=browser-value", headers["Cookie"])
    }
}