package com.abdownloadmanager.desktop.window.custom

import androidx.compose.runtime.*
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.window.v2.*
import androidx.compose.ui.window.DialogModalityType
import androidx.compose.ui.window.WindowDecoration
import androidx.compose.ui.window.WindowScope
import com.abdownloadmanager.shared.ui.util.LocalWindow
import com.abdownloadmanager.shared.util.ui.theme.UiScaledContent
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener


@Composable
fun BaseOptionDialog(
    onCloseRequest: () -> Unit,
    state: DialogState = rememberDialogState(),
    resizeable: Boolean = true,
    minSize: DpSize = DpSize.Unspecified,
    // Native dialogs (for example the .torrent file picker) take focus away from
    // this window. Keep the caller able to suppress the click-outside-to-close
    // behavior while such a dialog is open.
    closeOnFocusLoss: Boolean = true,
    // Allow temporarily lowering always-on-top so native OS/Portal file pickers
    // can appear in front of this dialog instead of being covered by it.
    alwaysOnTop: Boolean = true,
    content: @Composable WindowScope.() -> Unit,
) {
    DialogWindow(
        visible = true,
        state = state,
        decoration = WindowDecoration.Undecorated(),
        transparent = true,
        resizable = resizeable,
        //we need this to allow click outside
        modalityType = DialogModalityType.Modeless,
        onCloseRequest = onCloseRequest,
        minSize = minSize,
        alwaysOnTop = alwaysOnTop,
    ) {
        LaunchedEffect(window, alwaysOnTop) {
            if (window.isAlwaysOnTop != alwaysOnTop) {
                window.isAlwaysOnTop = alwaysOnTop
            }
        }
        val currentCloseOnFocusLoss by rememberUpdatedState(closeOnFocusLoss)
        val currentOnCloseRequest by rememberUpdatedState(onCloseRequest)
        val focusListener = remember {
            object : WindowFocusListener {
                override fun windowGainedFocus(e: WindowEvent?) {
                    //do nothing
                }

                override fun windowLostFocus(e: WindowEvent) {
                    if (currentCloseOnFocusLoss) {
                        currentOnCloseRequest()
                    }
                }
            }
        }
        DisposableEffect(window) {
            window.addWindowFocusListener(focusListener)
            onDispose {
                window.removeWindowFocusListener(focusListener)
            }
        }
//        window.subtractInset()
        CompositionLocalProvider(
            LocalWindow provides window,
        ) {
            UiScaledContent {
                content()
            }
        }
    }
}
