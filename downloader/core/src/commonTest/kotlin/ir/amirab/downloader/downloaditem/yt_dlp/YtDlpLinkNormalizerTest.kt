package ir.amirab.downloader.downloaditem.yt_dlp

import kotlin.test.Test
import kotlin.test.assertEquals

class YtDlpLinkNormalizerTest {
    @Test
    fun stripsBilibiliLocalePrefixAndKeepsQuery() {
        assertEquals(
            "https://www.bilibili.com/video/BV1ke411f74t/?spm_id_from=333.788&vd_source=abc",
            normalizeYtDlpLink(
                "https://www.bilibili.com/en/video/BV1ke411f74t/?spm_id_from=333.788&vd_source=abc"
            ),
        )
    }

    @Test
    fun stripsLocalePrefixForBangumi() {
        assertEquals(
            "https://www.bilibili.com/bangumi/play/ep1234",
            normalizeYtDlpLink("https://www.bilibili.com/en/bangumi/play/ep1234"),
        )
    }

    @Test
    fun keepsCanonicalBilibiliUrlUntouched() {
        val url = "https://www.bilibili.com/video/BV1ke411f74t/?p=2"
        assertEquals(url, normalizeYtDlpLink(url))
    }

    @Test
    fun keepsOtherSitesUntouched() {
        val url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        assertEquals(url, normalizeYtDlpLink(url))
    }

    @Test
    fun doesNotStripUnrelatedTwoLetterPath() {
        val url = "https://www.bilibili.com/space/12345"
        assertEquals(url, normalizeYtDlpLink(url))
    }
}
