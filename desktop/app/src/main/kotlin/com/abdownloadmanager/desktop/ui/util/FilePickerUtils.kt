package com.abdownloadmanager.desktop.ui.util

import androidx.compose.runtime.Composable
import com.abdownloadmanager.shared.ui.util.LocalWindow
import io.github.vinceglb.filekit.compose.PickerResultLauncher
import io.github.vinceglb.filekit.compose.rememberDirectoryPickerLauncher
import io.github.vinceglb.filekit.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.core.FileKitPlatformSettings
import io.github.vinceglb.filekit.core.PickerType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.EventQueue
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileFilter

@Composable
fun rememberMyDirectoryPickerLauncher(
    title: String? = null,
    initialDirectory: String? = null,
    attachToWindow: Boolean = true,
    onResult: (String?) -> Unit,
): PickerResultLauncher {
    return rememberDirectoryPickerLauncher(
        title = title,
        initialDirectory = initialDirectory,
        platformSettings = createPlatformSettings(
            attachToWindow = attachToWindow
        ),
        onResult = {
            onResult(it?.path)
        },
    )
}

@Composable
fun rememberMyFilePickerLauncher(
    title: String? = null,
    initialDirectory: String? = null,
    attachToWindow: Boolean = true,
    onResult: (String?) -> Unit,
    fileTypes: PickerType.File = PickerType.File()
): PickerResultLauncher {
    return rememberFilePickerLauncher(
        title = title,
        initialDirectory = initialDirectory,
        platformSettings = createPlatformSettings(
            attachToWindow = attachToWindow
        ),
        type = fileTypes,
        onResult = {
            onResult(it?.path)
        },
    )
}

// The XDG portal picker crashes the JVM on some Linux/Wayland setups. Use a plain
// Swing chooser for .torrent files: it stays modal without touching our Compose
// window hierarchy, and it never leaves native portal callbacks on the AWT thread.
suspend fun pickTorrentFilePath(): String? = withContext(Dispatchers.IO) {
    var picked: String? = null
    EventQueue.invokeAndWait {
        val chooser = JFileChooser(File(System.getProperty("user.home"), "Downloads")).apply {
            dialogTitle = "Select .torrent file"
            fileSelectionMode = JFileChooser.FILES_ONLY
            isMultiSelectionEnabled = false
            fileFilter = object : FileFilter() {
                override fun accept(f: File): Boolean =
                    f.isDirectory || f.name.endsWith(".torrent", ignoreCase = true)

                override fun getDescription(): String = "Torrent files (*.torrent)"
            }
        }
        picked = if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
            chooser.selectedFile.absolutePath
        } else {
            null
        }
    }
    picked
}

@Composable
fun createPlatformSettings(attachToWindow: Boolean): FileKitPlatformSettings {
    return FileKitPlatformSettings(
        // Do not even read LocalWindow when no parent is wanted: some dialogs are
        // composed before a window is available, and reading it would throw.
        parentWindow = if (attachToWindow) LocalWindow.current else null
    )
}
