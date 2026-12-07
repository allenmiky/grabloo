package ir.amirab.util.startup

import ir.amirab.util.platform.Platform
import java.awt.GraphicsEnvironment
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

object Utils {
    @get:Throws(Exception::class)
    val isRoot: Boolean
        get() = if (Platform.getCurrentPlatform() === Platform.Desktop.Windows) {
            false
        } else {
            // Runtime.exec(String) is deprecated since Java 18; ProcessBuilder is the replacement.
            val process = ProcessBuilder("whoami").redirectErrorStream(true).start()
            BufferedReader(InputStreamReader(process.inputStream)).use { it.readLine() } == "root"
        }

    /**
     * True when there is no usable display.
     *
     * This must never call [GraphicsEnvironment.getLocalGraphicsEnvironment]: that initialises the
     * native X11 toolkit, and on a machine with a stale XAUTHORITY cookie it throws AWTError instead
     * of returning a boolean. AutoStartManager asks this question from a background coroutine during
     * startup, so an X11 authorisation problem there used to abort the whole app before the UI ever
     * got a chance to start. [GraphicsEnvironment.isHeadless] only inspects the headless property /
     * DISPLAY variable and does not connect to the X server.
     */
    val isHeadless: Boolean
        get() = GraphicsEnvironment.isHeadless()
}
