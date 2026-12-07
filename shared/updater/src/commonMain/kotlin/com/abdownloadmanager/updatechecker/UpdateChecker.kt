package com.abdownloadmanager.updatechecker

import io.github.z4kn4fein.semver.Version
import ir.amirab.util.logger.appLogger

abstract class UpdateChecker(
    protected val currentVersion: Version,
) {
    val installedVersion: Version
        get() = currentVersion

    abstract suspend fun getMyPlatformLatestVersion(): UpdateInfo

    suspend fun check(): UpdateInfo? {
        val latest = getMyPlatformLatestVersion()
        require(latest.updateSource.isNotEmpty()) { "There is no release for this platform" }
        val normalizedInstalled = VersionComparator.normalizeInstalledVersion(currentVersion)
        val isNewer = VersionComparator.isNewerVersion(currentVersion, latest.version)
        appLogger.i {
            "[Updater] Version comparison: installed=$currentVersion (normalized=$normalizedInstalled), latest=${latest.version}, isNewer=$isNewer"
        }
        return latest.takeIf { isNewer }
    }
}
