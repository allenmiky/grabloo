package com.abdownloadmanager

import com.abdownloadmanager.updateapplier.UpdateApplier
import com.abdownloadmanager.updatechecker.UpdateChecker
import com.abdownloadmanager.updatechecker.UpdateInfo
import io.github.z4kn4fein.semver.Version
import ir.amirab.util.AppVersionTracker
import ir.amirab.util.logger.appLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException

sealed interface UpdateCheckStatus {
    data object IDLE : UpdateCheckStatus
    data object NoUpdate : UpdateCheckStatus
    data object NewUpdate : UpdateCheckStatus
    data class Error(val e: Throwable) : UpdateCheckStatus
    data object Checking : UpdateCheckStatus
}

sealed interface UpdateCheckOutcome {
    data class SkippedInterval(
        val lastCheckedAtMillis: Long,
        val remainingMillis: Long,
    ) : UpdateCheckOutcome

    data object NoUpdate : UpdateCheckOutcome

    data class NewUpdate(
        val info: UpdateInfo,
        val alreadyNotified: Boolean,
    ) : UpdateCheckOutcome

    data class Error(val throwable: Throwable) : UpdateCheckOutcome
}

class UpdateManager(
    private val updateChecker: UpdateChecker,
    private val updateApplier: UpdateApplier,
    private val appVersionTracker: AppVersionTracker,
    private val lastUpdateCheckStorage: LastUpdateCheckStorage = InMemoryLastUpdateCheckStorage(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private var _newVersionData: MutableStateFlow<UpdateInfo?> = MutableStateFlow(null)
    val newVersionData = _newVersionData.asStateFlow()
    private val _updateCheckStatus: MutableStateFlow<UpdateCheckStatus> = MutableStateFlow(UpdateCheckStatus.IDLE)
    val updateCheckStatus = _updateCheckStatus.asStateFlow()

    private val checkMutex = Mutex()
    private val notifiedVersions = mutableSetOf<Version>()

    suspend fun cleanDownloadedFiles() {
        runCatching {
            updateApplier.cleanup()
        }.onFailure {
            it.printStackTrace()
        }
    }

    fun isUpdateSupported(): Boolean {
        return updateApplier.updateSupported()
    }

    suspend fun checkForUpdate(): UpdateInfo? {
        return (checkForUpdate(force = true) as? UpdateCheckOutcome.NewUpdate)?.info
    }

    suspend fun checkForUpdate(force: Boolean): UpdateCheckOutcome = checkMutex.withLock {
        val now = clock()
        val lastCheckedAt = lastUpdateCheckStorage.getLastSuccessfulCheckAtMillis()
        val elapsedMillis = lastCheckedAt?.let { now - it }
        val intervalExpired = lastCheckedAt == null ||
            elapsedMillis == null ||
            elapsedMillis < 0L ||
            elapsedMillis >= CHECK_INTERVAL_MS

        appLogger.i {
            "[Updater] Check invoked (force=$force): installed=${updateChecker.installedVersion}, lastCheckAt=${lastCheckedAt ?: "never"}, intervalExpired=$intervalExpired, elapsedMs=$elapsedMillis"
        }

        if (!force && lastCheckedAt != null && elapsedMillis != null && elapsedMillis in 0L until CHECK_INTERVAL_MS) {
            val remaining = (CHECK_INTERVAL_MS - elapsedMillis).coerceAtLeast(0L)
            appLogger.i {
                "[Updater] Skipping update check & notification: 12h interval has not expired (remainingMs=$remaining)"
            }
            return@withLock UpdateCheckOutcome.SkippedInterval(
                lastCheckedAtMillis = lastCheckedAt,
                remainingMillis = remaining,
            )
        }

        _updateCheckStatus.update { UpdateCheckStatus.Checking }
        return@withLock try {
            val checkedData = updateChecker.check()
            lastUpdateCheckStorage.setLastSuccessfulCheckAtMillis(now)
            if (checkedData == null) {
                _newVersionData.update { null }
                _updateCheckStatus.value = UpdateCheckStatus.NoUpdate
                appLogger.i {
                    "[Updater] Result: already up to date (installed=${updateChecker.installedVersion}); notification NOT shown"
                }
                UpdateCheckOutcome.NoUpdate
            } else {
                val alreadyNotified = checkedData.version in notifiedVersions
                notifiedVersions.add(checkedData.version)
                _newVersionData.update { checkedData }
                _updateCheckStatus.value = UpdateCheckStatus.NewUpdate
                appLogger.i {
                    "[Updater] Result: update available (${checkedData.version} > ${updateChecker.installedVersion}); showNotification=${!alreadyNotified} (alreadyNotified=$alreadyNotified)"
                }
                UpdateCheckOutcome.NewUpdate(
                    info = checkedData,
                    alreadyNotified = alreadyNotified,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _updateCheckStatus.update { UpdateCheckStatus.Error(e) }
            appLogger.w(e) {
                "[Updater] Update check failed gracefully (timestamp not saved; suppressing popup on silent check): ${e.message}"
            }
            UpdateCheckOutcome.Error(e)
        }
    }

    suspend fun remainingIntervalMillis(): Long {
        val lastCheckedAt = lastUpdateCheckStorage.getLastSuccessfulCheckAtMillis() ?: return CHECK_INTERVAL_MS
        val elapsed = clock() - lastCheckedAt
        if (elapsed < 0L || elapsed >= CHECK_INTERVAL_MS) return 0L
        return (CHECK_INTERVAL_MS - elapsed).coerceAtLeast(0L)
    }

    suspend fun update() {
        _newVersionData.value?.let {
            if (updateApplier.updateSupported()) {
                updateApplier.applyUpdate(it)
            }
        }
    }

    companion object {
        const val CHECK_INTERVAL_MS: Long = 12 * 60 * 60 * 1000L
    }
}
