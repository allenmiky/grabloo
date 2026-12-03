package com.abdownloadmanager.shared.downloaderinui.yt_dlp

import com.abdownloadmanager.shared.downloaderinui.add.resolveSuggestedNameUpdate
import com.abdownloadmanager.shared.downloaderinui.hls.HLSLinkChecker
import ir.amirab.downloader.connection.Connection
import ir.amirab.downloader.connection.HttpDownloaderClient
import ir.amirab.downloader.connection.response.HttpResponseInfo
import ir.amirab.downloader.downloaditem.http.IHttpBasedDownloadCredentials
import ir.amirab.downloader.downloaditem.http.IHttpDownloadCredentials
import ir.amirab.downloader.downloaditem.yt_dlp.YtDlpDownloadCredentials
import ir.amirab.downloader.downloaditem.yt_dlp.YtDlpNotInstalledException
import ir.amirab.downloader.utils.FileNameUtil
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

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

    @Test
    fun testGenericResponseTitleDoesNotOverwriteCredentialsTitle() {
        val checker = YtDlpLinkChecker(
            initialCredentials = YtDlpDownloadCredentials(
                link = "https://cdn.example.com/hls/playlist.m3u8",
                title = "NatGeo Wildlife Special.mp4",
            ),
            binDir = File("/nonexistent"),
        )

        checker.infoUpdated(
            YtDlpResponseInfo(
                title = "playlist",
                fileSize = 10_000_000L,
                isLive = false,
            )
        )

        assertEquals("NatGeo Wildlife Special.mp4", checker.suggestedName.value)
    }

    @Test
    fun testResolveSuggestedNameUpdateProtectsExtensionTitleAndUpgradesGenericNames() {
        // Never overwrite extension-supplied human title with CDN/manifest garbage
        assertEquals(
            "Awesome Documentary.mp4",
            resolveSuggestedNameUpdate("Awesome Documentary.mp4", "videoplayback", userEdited = false)
        )
        assertEquals(
            "Awesome Documentary.mp4",
            resolveSuggestedNameUpdate("Awesome Documentary.mp4", "playlist.mp4", userEdited = false)
        )
        // Extension title without extension gains real container extension
        assertEquals(
            "Awesome Documentary.webm",
            resolveSuggestedNameUpdate("Awesome Documentary", "playlist.webm", userEdited = false)
        )
        // Generic URL placeholder ("watch") upgrades to real yt-dlp title
        assertEquals(
            "Actual Video Title.mp4",
            resolveSuggestedNameUpdate("watch", "Actual Video Title.mp4", userEdited = false)
        )
        // Manual user edits are never overwritten
        assertEquals(
            "Custom User Name.mp4",
            resolveSuggestedNameUpdate("Custom User Name.mp4", "Another Title.mp4", userEdited = true)
        )
        assertTrue(FileNameUtil.isGenericMediaName("playlist.mp4"))
        assertTrue(FileNameUtil.isGenericMediaName("watch"))
        assertFalse(FileNameUtil.isGenericMediaName("abc.m3u8"))
    }

    @Test
    fun testHlsLinkCheckerEmitsSuggestedNameOnInfoUpdate() {
        val dummyClient = object : HttpDownloaderClient() {
            override suspend fun actualHead(
                credentials: IHttpDownloadCredentials,
                start: Long?,
                end: Long?,
            ): HttpResponseInfo = error("not used in unit test")

            override suspend fun actualConnect(
                credentials: IHttpBasedDownloadCredentials,
                start: Long?,
                end: Long?,
            ): Connection<HttpResponseInfo> = error("not used in unit test")
        }
        val checker = HLSLinkChecker(
            credentials = ir.amirab.downloader.downloaditem.hls.HLSDownloadCredentials(
                link = "https://cdn.example.com/cool-lecture.m3u8",
            ),
            client = dummyClient,
        )

        checker.infoUpdated(null)

        assertEquals("cool-lecture.m3u8", checker.suggestedName.value)
    }
}
