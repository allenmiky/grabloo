package com.abdownloadmanager

import com.abdownloadmanager.updateapplier.UpdateApplier
import com.abdownloadmanager.updatechecker.UpdateChecker
import com.abdownloadmanager.updatechecker.UpdateInfo
import com.abdownloadmanager.updatechecker.UpdateSource
import com.abdownloadmanager.updatechecker.VersionComparator
import io.github.z4kn4fein.semver.Version
import ir.amirab.util.AppVersionTracker
import ir.amirab.util.platform.Arch
import ir.amirab.util.platform.Platform
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateCheckerAndManagerTest {

    private class FakeUpdateChecker(
        installed: Version,
        private val provider: suspend () -> UpdateInfo,
    ) : UpdateChecker(installed) {
        var calls: Int = 0
        override suspend fun getMyPlatformLatestVersion(): UpdateInfo {
            calls += 1
            return provider()
        }
    }

    private object NoOpUpdateApplier : UpdateApplier {
        override fun updateSupported(): Boolean = true
        override suspend fun applyUpdate(updateInfo: UpdateInfo) = Unit
        override suspend fun cleanup() = Unit
    }

    private fun sampleUpdateInfo(version: Version) = UpdateInfo(
        version = version,
        platform = Platform.Desktop.Linux,
        arch = Arch.getCurrentArch(),
        updateSource = listOf(
            UpdateSource.DirectDownloadLink(
                link = "https://example.com/Grabbo_${version}_linux_x64.tar.gz",
                name = "Grabbo_${version}_linux_x64.tar.gz",
                hash = null,
                installableArch = InstallableArch.fromString("x64"),
            )
        ),
        changeLog = "Release $version",
    )

    private fun makeManager(
        installed: String,
        latest: String,
        storage: LastUpdateCheckStorage = InMemoryLastUpdateCheckStorage(),
        clock: () -> Long = { 1_700_000_000_000L },
        failing: Boolean = false,
    ): Pair<UpdateManager, FakeUpdateChecker> {
        val installedVer = Version.parse(installed)
        val latestVer = VersionComparator.parseVersionOrNull(latest)!!
        val checker = FakeUpdateChecker(installedVer) {
            if (failing) error("Network timeout")
            sampleUpdateInfo(latestVer)
        }
        val manager = UpdateManager(
            updateChecker = checker,
            updateApplier = NoOpUpdateApplier,
            appVersionTracker = AppVersionTracker(previousVersion = { null }, currentVersion = installedVer),
            lastUpdateCheckStorage = storage,
            clock = clock,
        )
        return manager to checker
    }

    @Test
    fun semverScenariosMatchExpectedNotifications(): Unit = runBlocking {
        val cases = listOf(
            Triple("1.0.0", "1.0.0", false),
            Triple("1.0.0", "1.0.1", true),
            Triple("1.0.0", "1.1.0", true),
            Triple("1.0.0", "2.0.0", true),
            Triple("2.0.0", "1.0.0", false),
            Triple("1.2.0", "1.2.0", false),
            Triple("1.0.0-main-snapshot", "v1.0.0", false),
            Triple("1.0.0-untagged", "v1.0.0", false),
            Triple("1.0.0-sha.abc12", "1.0.0", false),
            Triple("1.0.0-main-snapshot", "v1.0.1", true),
            Triple("1.0.0-beta.1", "v1.0.0", true),
        )

        for ((installed, latest, expectedNotify) in cases) {
            val (manager, _) = makeManager(installed, latest)
            val outcome = manager.checkForUpdate(force = false)
            if (expectedNotify) {
                val update = assertIs<UpdateCheckOutcome.NewUpdate>(
                    outcome,
                    "Expected update notification for installed=$installed latest=$latest",
                )
                assertFalse(update.alreadyNotified)
            } else {
                assertIs<UpdateCheckOutcome.NoUpdate>(
                    outcome,
                    "Expected NO notification for installed=$installed latest=$latest",
                )
            }
        }
    }

    @Test
    fun versionParsingHandlesPrefixesAndWhitespace() {
        assertEquals(Version(1, 0, 0), VersionComparator.parseVersionOrNull("v1.0.0"))
        assertEquals(Version(1, 2, 3), VersionComparator.parseVersionOrNull(" V1.2.3 "))
        assertNull(VersionComparator.parseVersionOrNull("invalid-tag"))
        assertNull(VersionComparator.parseVersionOrNull(""))
    }

    @Test
    fun twelveHourIntervalPersistsAcrossSimulatedRestarts(): Unit = runBlocking {
        val tempDir = Files.createTempDirectory("grabbo-updater-test").toFile()
        try {
            val stateFile = tempDir.resolve(".last_check")
            var nowMs = 1_700_000_000_000L

            // Launch 1: initial run -> performs check & persists timestamp
            val (manager1, checker1) = makeManager(
                installed = "1.0.0-main-snapshot",
                latest = "v1.0.0",
                storage = FileLastUpdateCheckStorage(stateFile),
                clock = { nowMs },
            )
            assertIs<UpdateCheckOutcome.NoUpdate>(manager1.checkForUpdate(force = false))
            assertEquals(1, checker1.calls)
            assertNotNull(FileLastUpdateCheckStorage(stateFile).getLastSuccessfulCheckAtMillis())

            // Launch 2 (2 hours later): new UpdateManager instance reads persisted file & skips API check
            nowMs += 2 * 60 * 60 * 1000L
            val (manager2, checker2) = makeManager(
                installed = "1.0.0-main-snapshot",
                latest = "v1.0.1",
                storage = FileLastUpdateCheckStorage(stateFile),
                clock = { nowMs },
            )
            val skipped = assertIs<UpdateCheckOutcome.SkippedInterval>(manager2.checkForUpdate(force = false))
            assertEquals(0, checker2.calls)
            assertEquals(10 * 60 * 60 * 1000L, skipped.remainingMillis)

            // Manual check bypasses 12h interval when forced
            val forced = assertIs<UpdateCheckOutcome.NewUpdate>(manager2.checkForUpdate(force = true))
            assertEquals(1, checker2.calls)
            assertEquals(Version(1, 0, 1), forced.info.version)

            // Launch 3 (12 hours + 1 ms after Launch 2 forced check): interval expired -> checks automatically
            nowMs += UpdateManager.CHECK_INTERVAL_MS + 1L
            val (manager3, checker3) = makeManager(
                installed = "1.0.0",
                latest = "v1.0.2",
                storage = FileLastUpdateCheckStorage(stateFile),
                clock = { nowMs },
            )
            val updated = assertIs<UpdateCheckOutcome.NewUpdate>(manager3.checkForUpdate(force = false))
            assertEquals(1, checker3.calls)
            assertEquals(Version(1, 0, 2), updated.info.version)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun apiFailuresDoNotSaveTimestampOrShowUpdate(): Unit = runBlocking {
        var nowMs = 1_700_000_000_000L
        val storage = InMemoryLastUpdateCheckStorage()
        val (manager, checker) = makeManager(
            installed = "1.0.0",
            latest = "v1.0.1",
            storage = storage,
            clock = { nowMs },
            failing = true,
        )

        val outcome = manager.checkForUpdate(force = false)
        assertIs<UpdateCheckOutcome.Error>(outcome)
        assertEquals(1, checker.calls)
        assertNull(storage.getLastSuccessfulCheckAtMillis())
        assertNull(manager.newVersionData.value)
        assertIs<UpdateCheckStatus.Error>(manager.updateCheckStatus.value)
    }

    @Test
    fun repeatedSessionCheckFlagsDuplicateNotificationForSameVersion(): Unit = runBlocking {
        var nowMs = 1_700_000_000_000L
        val storage = InMemoryLastUpdateCheckStorage()
        val (manager, _) = makeManager(
            installed = "1.0.0",
            latest = "v1.1.0",
            storage = storage,
            clock = { nowMs },
        )

        val first = assertIs<UpdateCheckOutcome.NewUpdate>(manager.checkForUpdate(force = false))
        assertFalse(first.alreadyNotified)

        nowMs += UpdateManager.CHECK_INTERVAL_MS + 1000L
        val second = assertIs<UpdateCheckOutcome.NewUpdate>(manager.checkForUpdate(force = false))
        assertTrue(second.alreadyNotified)
    }
}
