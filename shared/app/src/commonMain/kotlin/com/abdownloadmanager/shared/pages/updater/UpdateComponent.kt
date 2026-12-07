package com.abdownloadmanager.shared.pages.updater

import com.abdownloadmanager.UpdateCheckOutcome
import com.abdownloadmanager.UpdateManager
import com.abdownloadmanager.resources.Res
import com.abdownloadmanager.shared.pagemanager.NotificationSender
import com.abdownloadmanager.shared.ui.widget.MessageDialogType
import com.abdownloadmanager.shared.util.AppVersion
import com.abdownloadmanager.shared.util.BaseComponent
import com.abdownloadmanager.shared.util.mvi.ContainsEffects
import com.abdownloadmanager.shared.util.mvi.supportEffects
import com.arkivanov.decompose.ComponentContext
import ir.amirab.util.compose.asStringSource
import ir.amirab.util.logger.appLogger
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent

class UpdateComponent(
    ctx: ComponentContext,
    private val notificationSender: NotificationSender,
    private val updateManager: UpdateManager,
) : BaseComponent(ctx),
    ContainsEffects<UpdateComponent.Effects> by supportEffects(),
    KoinComponent {

    fun isUpdateSupported(): Boolean {
        return updateManager.isUpdateSupported()
    }

    val currentVersion = AppVersion.get()
    val showNewUpdate = MutableStateFlow(false)
    val newVersionData = updateManager.newVersionData
    private var updateApplierJob: Job? = null
    private var checkJob: Job? = null

    val updateCheckStatus = updateManager.updateCheckStatus

    fun performUpdate() {
        updateApplierJob?.cancel()
        updateApplierJob = scope.launch {
            try {
                updateManager.update()
            } catch (e: Exception) {
                showMessage(e)
            }
        }
    }

    private fun showMessage(e: Exception) {
        e.printStackTrace()
        notificationSender.sendDialogNotification(
            Res.string.update_error.asStringSource(),
            e.localizedMessage.orEmpty().asStringSource(),
            type = MessageDialogType.Error,
        )
    }

    fun showNewUpdate() {
        showNewUpdate.update { true }
    }

    fun requestCheckForUpdate(
        silent: Boolean = false,
        force: Boolean = !silent,
    ) {
        if (silent && checkJob?.isActive == true) {
            return
        }
        checkJob = scope.launch {
            if (!silent) {
                sendEffect(Effects.CheckingForUpdate)
            }
            when (val outcome = updateManager.checkForUpdate(force = force)) {
                is UpdateCheckOutcome.SkippedInterval -> {
                    appLogger.i {
                        "[Updater] Startup/background check skipped; remainingMs=${outcome.remainingMillis}"
                    }
                }

                UpdateCheckOutcome.NoUpdate -> {
                    if (!silent) {
                        sendEffect(Effects.NoUpdate)
                    }
                }

                is UpdateCheckOutcome.NewUpdate -> {
                    if (silent && outcome.alreadyNotified) {
                        appLogger.i {
                            "[Updater] Duplicate update popup suppressed for version=${outcome.info.version}"
                        }
                    } else {
                        sendEffect(Effects.NewUpdate)
                        showNewUpdate()
                    }
                }

                is UpdateCheckOutcome.Error -> {
                    if (!silent) {
                        sendEffect(Effects.Error(outcome.throwable))
                    }
                }
            }
        }
    }

    fun requestClose() {
        showNewUpdate.update { false }
    }

    sealed interface Effects {
        data object CheckingForUpdate : Effects
        data object NoUpdate : Effects
        data object NewUpdate : Effects
        data class Error(val throwable: Throwable) : Effects
    }
}
