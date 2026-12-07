package com.abdownloadmanager.updatechecker

import com.abdownloadmanager.ArtifactUtil
import com.abdownloadmanager.github.GithubApi
import io.github.z4kn4fein.semver.Version
import ir.amirab.util.logger.appLogger
import ir.amirab.util.platform.Arch
import ir.amirab.util.platform.Platform

class GithubUpdateChecker(
    currentVersion: Version,
    private val githubApi: GithubApi,
) : UpdateChecker(currentVersion) {
    override suspend fun getMyPlatformLatestVersion(): UpdateInfo {
        return getLatestVersionsForThisDevice()
    }

    private suspend fun getLatestVersionsForThisDevice(): UpdateInfo {
        val release = githubApi.getLatestReleases()
        val currentPlatform = Platform.getCurrentPlatform()
        val currentArch = Arch.getCurrentArch()
        val updateSources = mutableListOf<UpdateSource>()
        var foundVersion: Version? = null
        var initializedVersionFromAssetNames = false
        for (asset in release.assets) {
            val v = ArtifactUtil.getArtifactInfo(asset.name) ?: continue
            if (v.platform != currentPlatform) continue
            // universal builds should be installed on any arch
            if (!v.arch.isCompatible(currentArch)) continue
            if (!initializedVersionFromAssetNames) {
                foundVersion = v.version
                initializedVersionFromAssetNames = true
            }
            val isHashFile = asset.name.endsWith(".md5")
            if (isHashFile) {
                // nothing for now!
            } else {
                updateSources.add(
                    UpdateSource.DirectDownloadLink(
                        link = asset.downloadLink,
                        name = asset.name,
                        hash = null,
                        installableArch = v.arch,
                    )
                )
            }
        }
        val tagVersion = VersionComparator.parseVersionOrNull(release.version)
        val resolvedVersion = foundVersion
            ?: tagVersion
            ?: error("Unable to parse latest release version from tag '${release.version}'")
        appLogger.i {
            "[Updater] Fetched GitHub release: rawTag='${release.version}', tagVersion=$tagVersion, assetVersion=$foundVersion, resolvedVersion=$resolvedVersion, platform=$currentPlatform, arch=$currentArch, matchingAssets=${updateSources.size}"
        }
        return UpdateInfo(
            version = resolvedVersion,
            platform = currentPlatform,
            arch = currentArch,
            changeLog = release.body ?: "",
            updateSource = updateSources,
        )
    }
}
