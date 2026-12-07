package com.abdownloadmanager.updatechecker

import io.github.z4kn4fein.semver.Version

/**
 * Semantic version parsing and comparison helpers for update checks.
 */
object VersionComparator {
    fun parseVersionOrNull(raw: String?): Version? {
        val cleaned = raw
            ?.trim()
            ?.removePrefix("v")
            ?.removePrefix("V")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        return runCatching { Version.parse(cleaned) }.getOrNull()
    }

    /**
     * Branch/local snapshot suffixes (e.g. `1.0.0-main-snapshot`, `1.0.0-sha.123ab`,
     * `1.0.0-untagged`) are produced for source/branch builds on top of the release
     * baseline and should not trigger a false update against the same stable version.
     */
    fun isBranchOrSnapshotPreRelease(preRelease: String?): Boolean {
        val normalized = preRelease?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return false
        return normalized == "untagged" ||
            normalized == "dev" ||
            normalized.startsWith("dev.") ||
            normalized.startsWith("dev-") ||
            normalized.startsWith("sha.") ||
            normalized == "snapshot" ||
            normalized.endsWith("-snapshot") ||
            normalized.endsWith(".snapshot")
    }

    fun normalizeInstalledVersion(version: Version): Version {
        val strippedPreRelease = if (isBranchOrSnapshotPreRelease(version.preRelease)) {
            null
        } else {
            version.preRelease
        }
        return version.copy(
            preRelease = strippedPreRelease,
            buildMetadata = null,
        )
    }

    fun isNewerVersion(installed: Version, latest: Version): Boolean {
        val normalizedInstalled = normalizeInstalledVersion(installed)
        val normalizedLatest = latest.copy(buildMetadata = null)
        return normalizedLatest > normalizedInstalled
    }
}
