package com.abdownloadmanager.shared.downloaderinui.yt_dlp

import ir.amirab.downloader.downloaditem.yt_dlp.YtDlpDownloadCredentials
import ir.amirab.downloader.downloaditem.yt_dlp.YtDlpNotInstalledException
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class YtDlpLinkCheckerTest {

    @Test
    fun testFallbackNameUsesCredentialsTitleWhenResponseInfoIsNull() {
        val checker = YtDlpLinkChecker(
            initialCredentials = YtDlpDownloadCredentials(
                link = "https://hls.ksfwni.cn/videos5/abc/abc.m3u8?",
                title = "My Protected Video",
            ),
            binDir = File("/nonexistent"),
        )

        checker.infoUpdated(null)

        assertEquals("My Protected Video", checker.suggestedName.value)
        assertNull(checker.downloadSize.value)
    }

    @Test
    fun testFallbackNameUsesUrlNameWhenBothResponseAndTitleAreMissing() {
        val checker = YtDlpLinkChecker(
            initialCredentials = YtDlpDownloadCredentials(
                link = "https://hls.ksfwni.cn/videos5/abc/abc.m3u8?",
            ),
            binDir = File("/nonexistent"),
        )

        checker.infoUpdated(null)

        assertEquals("abc.m3u8", checker.suggestedName.value)
        assertNull(checker.downloadSize.value)
    }

    @Test
    fun testActualCheckProceedsToYtDlpForM3u8OnNonListedDomain() {
        val checker = YtDlpLinkChecker(
            initialCredentials = YtDlpDownloadCredentials(
                link = "https://hls.ksfwni.cn/videos5/abc/abc.m3u8?",
            ),
            binDir = File("/nonexistent"),
        )

        assertFailsWith<YtDlpNotInstalledException> {
            runBlocking {
                checker.actualCheck(checker.credentials.value)
            }
        }
    }
}
