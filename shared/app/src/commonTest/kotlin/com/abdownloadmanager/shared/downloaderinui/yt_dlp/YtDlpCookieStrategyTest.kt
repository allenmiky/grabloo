package com.abdownloadmanager.shared.downloaderinui.yt_dlp

import ir.amirab.downloader.downloaditem.yt_dlp.YtDlpCli
import ir.amirab.downloader.downloaditem.yt_dlp.YtDlpCommandFailedException
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class YtDlpCookieStrategyTest {

    private fun createMockYtDlp(dir: File, scriptBody: String): File {
        val script = File(dir, "mock-yt-dlp.sh")
        script.writeText("#!/usr/bin/env bash\n$scriptBody\n")
        script.setExecutable(true)
        return script
    }

    @Test
    fun youtubeSkipsBrokenBrowserCookiesWhenCookielessSucceeds() = runBlocking {
        val tempDir = Files.createTempDirectory("ytdlp_cookie_test").toFile()
        try {
            val logFile = File(tempDir, "calls.log")
            val mockBin = createMockYtDlp(
                tempDir,
                """
                echo "$*" >> "${logFile.absolutePath}"
                if echo "$*" | grep -q -- "--cookies"; then
                  echo "ERROR: [youtube] G8PU1HjZZj4: The page needs to be reloaded." >&2
                  exit 1
                fi
                echo '{"title":"Public Video","duration":120,"is_live":false,"formats":[{"format_id":"18","ext":"mp4","resolution":"640x360","vcodec":"avc1","acodec":"mp4a","protocol":"https","url":"https://example.com/v.mp4"}],"requested_formats":[{"format_id":"18","ext":"mp4","resolution":"640x360","vcodec":"avc1","acodec":"mp4a","protocol":"https","url":"https://example.com/v.mp4"}]}'
                """.trimIndent()
            )

            val info = YtDlpCli.fetchVideoInfo(
                binaryPath = mockBin.absolutePath,
                link = "https://www.youtube.com/watch?v=G8PU1HjZZj4&list=RDG8PU1HjZZj4&start_radio=1",
                ytCookies = ".youtube.com\tTRUE\t/\tTRUE\t0\tSID\tbroken_session",
                headers = mapOf("Referer" to "https://www.youtube.com/", "Cookie" to "SID=broken_session"),
            )

            assertEquals("Public Video", info.title)
            val calls = logFile.readLines()
            assertEquals(1, calls.size)
            assertFalse("--cookies" in calls.single())
            assertFalse("Cookie:" in calls.single())
            assertTrue("Referer: https://www.youtube.com/" in calls.single())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun youtubeRetriesWithCookiesWhenCookielessHitsAuthGate() = runBlocking {
        val tempDir = Files.createTempDirectory("ytdlp_cookie_auth_test").toFile()
        try {
            val logFile = File(tempDir, "calls.log")
            val mockBin = createMockYtDlp(
                tempDir,
                """
                echo "$*" >> "${logFile.absolutePath}"
                if ! echo "$*" | grep -q -- "--cookies"; then
                  echo "ERROR: [youtube] priv123: Sign in to confirm you're not a bot" >&2
                  exit 1
                fi
                echo '{"title":"Members Video","duration":60,"is_live":false,"formats":[{"format_id":"18","ext":"mp4","resolution":"640x360","vcodec":"avc1","acodec":"mp4a","protocol":"https","url":"https://example.com/priv.mp4"}],"requested_formats":[{"format_id":"18","ext":"mp4","resolution":"640x360","vcodec":"avc1","acodec":"mp4a","protocol":"https","url":"https://example.com/priv.mp4"}]}'
                """.trimIndent()
            )

            val info = YtDlpCli.fetchVideoInfo(
                binaryPath = mockBin.absolutePath,
                link = "https://youtu.be/priv123",
                ytCookies = ".youtube.com\tTRUE\t/\tTRUE\t0\tSID\tvalid_session",
                headers = mapOf("User-Agent" to "TestUA"),
            )

            assertEquals("Members Video", info.title)
            val calls = logFile.readLines()
            assertEquals(2, calls.size)
            assertFalse("--cookies" in calls[0])
            assertTrue("--cookies" in calls[1])
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun nonYoutubeUsesCookiesFirstAndFallsBackCookielessOnSessionReloadError() = runBlocking {
        val tempDir = Files.createTempDirectory("ytdlp_non_yt_cookie_test").toFile()
        try {
            val logFile = File(tempDir, "calls.log")
            val mockBin = createMockYtDlp(
                tempDir,
                """
                echo "$*" >> "${logFile.absolutePath}"
                if echo "$*" | grep -q -- "--cookies"; then
                  echo "ERROR: [generic] vid: The page needs to be reloaded." >&2
                  exit 1
                fi
                echo '{"title":"Other Site Video","duration":45,"is_live":false,"formats":[{"format_id":"1","ext":"mp4","resolution":"1280x720","vcodec":"avc1","acodec":"mp4a","protocol":"https","url":"https://other.example.com/v.mp4"}],"requested_formats":[{"format_id":"1","ext":"mp4","resolution":"1280x720","vcodec":"avc1","acodec":"mp4a","protocol":"https","url":"https://other.example.com/v.mp4"}]}'
                """.trimIndent()
            )

            val info = YtDlpCli.fetchVideoInfo(
                binaryPath = mockBin.absolutePath,
                link = "https://other.example.com/watch/123",
                ytCookies = ".other.example.com\tTRUE\t/\tTRUE\t0\tsess\tstale",
            )

            assertEquals("Other Site Video", info.title)
            val calls = logFile.readLines()
            assertEquals(2, calls.size)
            assertTrue("--cookies" in calls[0])
            assertFalse("--cookies" in calls[1])
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun surfacesRealYtDlpErrorInsteadOfHidingWhenBothAttemptsFail() = runBlocking {
        val tempDir = Files.createTempDirectory("ytdlp_cookie_fail_test").toFile()
        try {
            val mockBin = createMockYtDlp(
                tempDir,
                """
                if echo "$*" | grep -q -- "--cookies"; then
                  echo "ERROR: [youtube] bad123: The page needs to be reloaded." >&2
                else
                  echo "ERROR: [youtube] bad123: Video unavailable" >&2
                fi
                exit 1
                """.trimIndent()
            )

            val error = assertFailsWith<YtDlpCommandFailedException> {
                YtDlpCli.fetchVideoInfo(
                    binaryPath = mockBin.absolutePath,
                    link = "https://www.youtube.com/watch?v=bad123",
                    ytCookies = ".youtube.com\tTRUE\t/\tTRUE\t0\tSID\tbad",
                )
            }
            assertTrue(error.message.orEmpty().contains("Video unavailable"))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
