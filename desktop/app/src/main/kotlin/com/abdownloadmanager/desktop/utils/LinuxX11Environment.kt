package com.abdownloadmanager.desktop.utils

import com.sun.jna.Library
import com.sun.jna.Native
import ir.amirab.util.platform.Platform
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Repairs the X11 environment inherited by the packaged Linux launcher before AWT initialises.
 *
 * Linux sessions (especially Plasma/GNOME on Wayland with Xwayland) rotate the Xauthority file on
 * every login. A terminal, an autostart entry, or a desktop launcher that was created by an older
 * session can still export the previous file:
 *
 *   XAUTHORITY=/run/user/1000/gdm/Xauthority   (stale, cookie does not match)
 *   live Xwayland auth: /run/user/1000/xauth_XXXXXX
 *
 * Java reads XAUTHORITY in native code when the X11 toolkit starts, so changing the environment from
 * Java is only possible through libc. JNA is already bundled with the desktop app, which lets us set
 * the variable before [java.awt.GraphicsEnvironment] is touched.
 */
object LinuxX11Environment {
    private interface LibC : Library {
        fun setenv(name: String, value: String, overwrite: Int): Int
    }

    private val libc: LibC? by lazy {
        runCatching { Native.load("c", LibC::class.java) }.getOrNull()
    }

    private val localDisplayRegex = Regex("""^(?:unix)?:(\d+)(?:\.\d+)?$""")

    /**
     * Must run as early as possible in the GUI entry point, before any AWT class is loaded.
     *
     * Startup must never be blocked by this best-effort repair: if anything here fails the process
     * keeps the environment it inherited, which is exactly the behaviour before this existed.
     */
    fun repairIfNeeded() {
        if (Platform.getCurrentPlatform() !is Platform.Desktop.Linux) return
        runCatching { repair() }
    }

    private fun repair() {
        val currentDisplay = System.getenv("DISPLAY")?.trim().orEmpty()
        val display = repairDisplay(currentDisplay)
        val displayNumber = localDisplayNumber(display) ?: return

        val currentXauthority = System.getenv("XAUTHORITY")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        val liveXauthority = findXServerAuthFile(displayNumber)
            ?: findNewestRuntimeXauthority(currentXauthority)

        if (liveXauthority != null &&
            liveXauthority.isFile &&
            liveXauthority.canRead() &&
            liveXauthority.absolutePath != currentXauthority
        ) {
            setEnvironment("XAUTHORITY", liveXauthority.absolutePath)
        }
    }

    /**
     * If DISPLAY is unset, or points at a local display whose socket no longer exists, use the
     * lowest live local X socket. A remote/forwarded DISPLAY is left untouched.
     */
    private fun repairDisplay(currentDisplay: String): String {
        val currentNumber = localDisplayNumber(currentDisplay)
        val currentIsUsable = currentNumber != null && localSocket(currentNumber).exists()
        if (currentDisplay.isNotEmpty() && (currentNumber == null || currentIsUsable)) {
            return currentDisplay
        }
        val socketNumber = x11Sockets().minOrNull() ?: return currentDisplay
        val repaired = ":$socketNumber"
        setEnvironment("DISPLAY", repaired)
        return repaired
    }

    private fun localDisplayNumber(display: String): Int? {
        return localDisplayRegex.matchEntire(display)?.groupValues?.get(1)?.toIntOrNull()
    }

    private fun localSocket(displayNumber: Int): File = File("/tmp/.X11-unix/X$displayNumber")

    private fun x11Sockets(): List<Int> {
        return File("/tmp/.X11-unix")
            .listFiles { file ->
                file.name.startsWith("X") && file.name.drop(1).all(Char::isDigit)
            }
            ?.mapNotNull { it.name.drop(1).toIntOrNull() }
            .orEmpty()
    }

    /**
     * Finds the auth file the X server for this display actually uses. That is the only file that
     * is guaranteed to contain a matching cookie, so it is preferred over guessing by file time.
     *
     * Xorg/Xwayland pass it as `-auth <file>`. Compositors that spawn Xwayland pass it to the
     * launcher as `--xwayland-xauthority <file>` instead. Both forms are read from `/proc`.
     */
    private fun findXServerAuthFile(displayNumber: Int): File? {
        val procRoot = File("/proc")
        val selfPid = ProcessHandle.current().pid()
        val expectedDisplays = setOf(":$displayNumber", ":$displayNumber.0")

        return procRoot.listFiles()
            ?.asSequence()
            ?.mapNotNull { it.name.toLongOrNull() }
            ?.filter { it != selfPid }
            ?.mapNotNull { pid -> readCommandLine(pid) }
            ?.firstNotNullOfOrNull { args ->
                val ownsDisplay = args.any { it in expectedDisplays }
                if (!ownsDisplay) return@firstNotNullOfOrNull null
                val executable = args.firstOrNull()?.let { File(it).name }.orEmpty()
                val authPath = if (executable.startsWith("X")) {
                    optionValue(args, "-auth")
                } else {
                    optionValue(args, "--xwayland-xauthority")
                } ?: return@firstNotNullOfOrNull null
                File(authPath).takeIf { it.isFile && it.canRead() }
            }
    }

    private fun optionValue(args: List<String>, option: String): String? {
        args.forEachIndexed { index, arg ->
            if (arg == option) return args.getOrNull(index + 1)
            if (arg.startsWith("$option=")) return arg.substringAfter('=')
        }
        return null
    }

    private fun readCommandLine(pid: Long): List<String>? {
        return runCatching {
            File("/proc/$pid/cmdline")
                .takeIf { it.isFile }
                ?.readBytes()
                ?.let { String(it, StandardCharsets.UTF_8) }
                ?.trimEnd('\u0000')
                ?.takeIf { it.isNotEmpty() }
                ?.split('\u0000')
                ?.filter { it.isNotEmpty() }
        }.getOrNull()
    }

    /**
     * Fallback for systems where /proc does not expose the X server command line. The session
     * manager writes a fresh `xauth_*` file into XDG_RUNTIME_DIR on each login.
     */
    private fun findNewestRuntimeXauthority(currentXauthority: String?): File? {
        val currentFile = currentXauthority?.let(::File)
        val candidates = buildList {
            runtimeDirectory()?.listFiles { file ->
                file.isFile && file.name.startsWith("xauth_") && file.canRead()
            }?.let(::addAll)
            File(System.getProperty("user.home"), ".Xauthority")
                .takeIf { it.isFile && it.canRead() }
                ?.let(::add)
        }
        val newest = candidates.maxByOrNull { it.lastModified() } ?: return null

        // When the inherited file is readable and at least as new as the session file, keep it:
        // it may be a manually configured cookie that is still valid.
        if (currentFile != null && currentFile.isFile && currentFile.canRead() &&
            currentFile.lastModified() >= newest.lastModified()
        ) {
            return currentFile
        }
        return newest
    }

    private fun runtimeDirectory(): File? {
        val fromEnv = System.getenv("XDG_RUNTIME_DIR")
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.isDirectory }
        if (fromEnv != null) return fromEnv
        return File("/run/user")
            .listFiles { file -> file.isDirectory && file.canWrite() }
            ?.firstOrNull()
    }

    private fun setEnvironment(name: String, value: String) {
        runCatching { libc?.setenv(name, value, 1) }
    }
}
