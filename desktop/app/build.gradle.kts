import buildlogic.CiUtils
import buildlogic.versioning.*
import java.io.File
import com.mikepenz.aboutlibraries.plugin.DuplicateMode
import com.mikepenz.aboutlibraries.plugin.DuplicateRule
import dev.nucleusframework.desktop.application.dsl.TargetFormat
import ir.amirab.util.platform.Arch
import ir.amirab.util.platform.Platform
import ir.amirab.util.platform.isLinux
import ir.amirab.util.platform.isMac
import ir.amirab.util.platform.isWindows

plugins {
    id(MyPlugins.kotlin)
    id(MyPlugins.composeDesktop)
    id(Plugins.Kotlin.serialization)
    id(Plugins.ksp)
    id(Plugins.aboutLibraries)
    id(Plugins.kotlinRpc)
    id("ir.amirab.installer-plugin")
//    id(MyPlugins.proguardDesktop)
}


dependencies {
    implementation(libs.decompose)
    implementation(libs.decompose.jbCompose)

    implementation(libs.koin.core)

    implementation(libs.kotlin.serialization.json)

    implementation(libs.kotlin.coroutines.core)
    implementation(libs.kotlin.coroutines.swing)

    implementation(libs.kotlin.datetime)

    implementation(libs.compose.reorderable)

    implementation(libs.arrow.core)
    implementation(libs.arrow.optics)
    ksp(libs.arrow.opticKsp)

    implementation(libs.androidx.datastore)

    implementation(libs.aboutLibraries.core)
    implementation(libs.markdownRenderer.core)
    implementation(libs.composeFileKit) {
        exclude(group = "net.java.dev.jna")
    }
    implementation(libs.proxyVole) {
        exclude(group = "net.java.dev.jna")
    }
    implementation(libs.jna.core)
    implementation(libs.jna.platform)

    implementation(libs.kotlin.reflect) // used by kotlin-rpc
    implementation(libs.kotlinx.rpc.client)
    implementation(libs.kotlinx.rpc.client.ktor)
    implementation(libs.kotlinx.rpc.server)
    implementation(libs.kotlinx.rpc.server.ktor)
    implementation(libs.kotlinx.rpc.serializationJson)

    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.server.cio)

    // cli
    implementation(libs.clikit)

    implementation(project(":downloader:core"))
    implementation(project(":downloader:monitor"))

    implementation(project(":integration:server"))
    implementation(project(":desktop:shared"))
    implementation(project(":desktop:app-utils"))

    implementation(libs.composeNativeTray)
    implementation(libs.nucleus.aot)

    implementation(project(":shared:app"))
    implementation(project(":shared:utils"))
    implementation(project(":shared:updater"))
    implementation(project(":desktop:mac_utils"))
    implementation(project(":desktop:slf4j-impl"))
}

aboutLibraries {
    export {
        prettyPrint = true
    }
    library {
        mergePlatformArtifacts = true
        duplicationMode = DuplicateMode.MERGE
        duplicationRule = DuplicateRule.SIMPLE
    }
}

if (Platform.isLinux()) {
    // Chain native signal handlers (e.g. libtorrent4j's try_signal) back to HotSpot in dev runs.
    val jsigPath = "${System.getProperty("java.home")}/lib/libjsig.so"
    if (file(jsigPath).exists()) {
        val existingPreload = providers.environmentVariable("LD_PRELOAD").orNull
        val preloadValue = if (existingPreload.isNullOrBlank()) jsigPath else "$jsigPath:$existingPreload"
        tasks.withType<JavaExec>().configureEach {
            environment("LD_PRELOAD", preloadValue)
        }
    }
    // Stale terminals or Gradle daemons on Wayland/Xwayland can keep an outdated XAUTHORITY path
    // or stale DISPLAY across desktop restarts, causing AWTError (:0). Resolve live X11 settings at launch time.
    tasks.withType<JavaExec>().configureEach {
        doFirst {
            val runtimeDirPath = environment["XDG_RUNTIME_DIR"]?.toString()
                ?: System.getenv("XDG_RUNTIME_DIR")
            val runtimeDir = runtimeDirPath?.let { File(it) }?.takeIf { it.isDirectory }
                ?: File("/run/user").listFiles { d -> d.isDirectory && d.canWrite() }?.firstOrNull()
            val liveXauth = runtimeDir
                ?.listFiles { f -> f.isFile && f.name.startsWith("xauth_") && f.canRead() }
                ?.maxByOrNull { it.lastModified() }
                ?: File(System.getProperty("user.home"), ".Xauthority").takeIf { it.isFile && it.canRead() }

            val currentXauth = (environment["XAUTHORITY"]?.toString() ?: System.getenv("XAUTHORITY"))
                ?.takeIf { it.isNotBlank() }
            val currentXauthFile = currentXauth?.let { File(it) }
            val shouldReplaceXauth = currentXauthFile == null ||
                !currentXauthFile.canRead() ||
                (liveXauth != null &&
                    liveXauth.absolutePath != currentXauthFile.absolutePath &&
                    liveXauth.lastModified() > currentXauthFile.lastModified())
            if (shouldReplaceXauth && liveXauth != null) {
                environment("XAUTHORITY", liveXauth.absolutePath)
            }

            val currentDisplay = (environment["DISPLAY"]?.toString() ?: System.getenv("DISPLAY"))
                ?.takeIf { it.isNotBlank() }
            val localDisplayNum = currentDisplay
                ?.let { Regex("^:(\\d+)(?:\\.\\d+)?$").matchEntire(it)?.groupValues?.get(1) }
            val localSocketMissing = localDisplayNum != null &&
                !File("/tmp/.X11-unix/X$localDisplayNum").exists()
            if (currentDisplay == null || localSocketMissing) {
                val x11Dir = File("/tmp/.X11-unix")
                val socket = x11Dir.listFiles { f -> f.name.startsWith("X") && f.name.drop(1).all(Char::isDigit) }
                    ?.minByOrNull { it.name.drop(1).toInt() }
                if (socket != null) {
                    environment("DISPLAY", ":${socket.name.drop(1)}")
                }
            }
        }
    }
}

val isAOTEnabled = false

tasks.processResources {
    from(tasks.named("exportLibraryDefinitions"))
}

val cliBinaryName = "${getAppName()}Cli"
val nativeMessagingHostBinaryName = "${getAppName()}NativeMessagingHost"

val desktopPackageName = "com.abdownloadmanager.desktop"
nucleus {
    application {
//            val getProguardConfigurationsTask = tasks.getProguardConfigurations.get()
        buildTypes.release.proguard {
            isEnabled.set(false)
//                obfuscate.set(false)
//                optimize.set(true)
//                configurationFiles.from(
//                    project.fileTree("proguard"),
//                    getProguardConfigurationsTask.outputs.files.asFileTree.filter {
//                        !it.name.contains("r8")
//                    },
//                )
        }

        // Define the main class for the application.
        mainClass = "$desktopPackageName.AppKt"
        if (Platform.isLinux()) {
            // libtorrent4j's native try_signal installs SIGSEGV/SIGBUS handlers without chaining;
            // disable HotSpot's SIGSEGV-based implicit null checks on Linux so normal NPEs don't kill the JVM.
            jvmArgs(
                "-XX:+UnlockDiagnosticVMOptions",
                "-XX:-ImplicitNullChecks",
            )
        }
        // No javaHome override: the plugin jlinks from the resolved JVM toolchain
        // (JBR SDK 25, which ships jpackage). The previous Fedora-only overlay
        // (.custom-jdk) was gitignored, so it never existed on CI either.
        additionalLaunchers {
            create(cliBinaryName) {
                mainClass = "$desktopPackageName.cli.CliAppKt"
                winConsole = true
                jvmArgs(*defaultJvmArgs())
            }
            create(nativeMessagingHostBinaryName) {
                mainClass = "$desktopPackageName.nativemessaging.host.NativeMessagingHostKt"
                winConsole = true
                jvmArgs(
                    *defaultJvmArgs(),
                    // we don't want to write anything other than browser's stdio!
                    "-Xlog:disable"
                )
            }
        }
        nativeDistributions {
            cleanupNativeLibs = true
            aotCache {
                enabled = isAOTEnabled
            }
            modules(
                "java.instrument",
                "jdk.unsupported",
                "jdk.accessibility",
            )
            if (Platform.isLinux()) {
                // filekit library requires this module in linux.
                modules("jdk.security.auth")
            }
            packageVersion = getAppVersionStringForPackaging()
            packageName = getAppName()
            vendor = "Grabbo"
            description = "Manage and organize your download files better than before"
            homepage = "https://grabbo.app"
            appResourcesRootDir.set(project.layout.projectDirectory.dir("resources"))
            val menuGroupName = getPrettifiedAppName()
            licenseFile.set(rootProject.file("LICENSE"))
            targetFormats(TargetFormat.Rpm, TargetFormat.Deb)
            linux {
                appCategory = "Network"
                iconFile = project.file("icons/icon.png")
                menuGroup = menuGroupName
                shortcut = true
                debMaintainer = "Grabbo <support@grabbo.app>"
                rpmLicenseType = "Apache-2.0"
            }
            macOS {
                iconFile = project.file("icons/icon.icns")
                infoPlist {
                    extraKeysRawXml = """
                            <key>LSUIElement</key>
                            <string>true</string>
                        """.trimIndent()
                }
                if (Platform.isMac()) {
                    jvmArgs("-Dapple.awt.enableTemplateImages=true")
                }
            }
            windows {
                upgradeUuid = providers.gradleProperty("INSTALLER.WINDOWS.UPGRADE_UUID").orNull
                iconFile = project.file("icons/icon.ico")
                console = false
                dirChooser = true
                shortcut = true
                menuGroup = menuGroupName
                menu = true
            }
        }
    }
}

installerPlugin {
    dependsOn("createReleaseDistributable")
    outputFolder.set(layout.buildDirectory.dir("custom-installer"))
    windows {
        appName = getAppName()
        appDisplayName = getPrettifiedAppName()
        appVersion = getAppVersionStringForPackaging(TargetFormat.Exe)
        appDisplayVersion = getAppVersionString()
        appDataDirName = getAppDataDirName()
        inputDir = project.file("build/compose/binaries/main-release/app/${getAppName()}")
        outputFileName = getAppName()
        licenceFile = rootProject.file("LICENSE")
        iconFile = project.file("icons/icon.ico")
        nsisTemplate = project.file("resources/installer/nsis-script-template.nsi")
        extraParams = mapOf(
            "native_messaging_host_binary_name" to nativeMessagingHostBinaryName,
            "cli_binary_name" to cliBinaryName,
            "app_publisher" to "Grabbo",
            "app_version_with_build" to "${getAppVersionStringForPackaging(TargetFormat.Exe)}.0",
            "source_code_url" to "",
            "project_website" to "",
            "copyright" to "© 2024-present Grabbo",
            "header_image_file" to project.file("resources/installer/grabbo-header-image.bmp"),
            "sidebar_image_file" to project.file("resources/installer/grabbo-sidebar-image.bmp")
        )
    }
    macos {
        appName = getAppName()
        inputDir = project.file("build/compose/binaries/main-release/app/")
        appFileName = "${getAppName()}.app"
        backgroundImage = project.file("resources/installer/dmg_background.png")
        outputFileName = getAppName()
        licenseFile = rootProject.file("LICENSE")
        volumeIcon = project.file("icons/icon.icns")
    }
}

/**
 * Temporary workaround. needs to be improved by the plugin.
 * I want to add default jvm-args used by the default launcher.
 * however when I add a single item to the jvmArgs, all default values are gone!
 * so I have to manually add these default values to each additional launcher
 */
fun defaultJvmArgs(): Array<String> {
    fun appDir(vararg pathParts: String): String {
        /** For windows we need to pass '\\' to jpackage file, each '\' need to be escaped.
        Otherwise '$APPDIR\resources' is passed to jpackage,
        and '\r' is treated as a special character at run time.
         */
        val separator = if (Platform.isWindows()) "\\\\" else "/"
        return listOf($$"$APPDIR", *pathParts).joinToString(separator) { it }
    }

    return buildList {
        if (isAOTEnabled) {
            add("-XX:AOTCache=${appDir("app.aot")}")
        }
//        add("-Djpackage.app-version=1.0.0")
        add("-Dcompose.application.resources.dir=${appDir("resources")}")
        add("-Dcompose.application.configure.swing.globals=true")
        add("--enable-native-access=ALL-UNNAMED")
        add("-Dnucleus.executable.type=dev")
        add("-Dnucleus.app.id=${getAppName()}")
        add("-Dredhat.crypto-policies=false")
        if (Platform.isMac()) {
            add("-Dapple.awt.enableTemplateImages=true")
        }
        if (Platform.isLinux()) {
            add("-XX:+UnlockDiagnosticVMOptions")
            add("-XX:-ImplicitNullChecks")
        }
        add("-Dskiko.library.path=${appDir()}")
    }.toTypedArray()
}

fun Task.dependsOnAOT() {
    if (isAOTEnabled) {
        dependsOn("generateReleaseAotCache")
    }
}

/**
 * Fedora/Red Hat used to need a post-processing step here: their OpenJDK patches
 * java.security with `include redhat/${redhat.crypto-policies}/...`, and that include
 * resolves to a missing file inside a jlink'd runtime, crashing the app on startup.
 *
 * Not needed anymore. The runtime is jlinked from JBR SDK 25, whose java.security has
 * no redhat include at all. Removing this also unblocks the configuration cache: the
 * doLast closure below captured the build script object, which cannot be serialized.
 */

val postReleaseDistributable = tasks.register("postReleaseDistributable") {
    dependsOn("createReleaseDistributable")
    description = "Any modification need to be added to the app distributable folder, should be added here"
    dependsOnAOT()
}
installerPlugin.dependsOn(postReleaseDistributable)

// ======= begin of GitHub action stuff
val ciDir = CiUtils.getCiDir(project)

val appPackageNameByComposePlugin
    get() = requireNotNull(nucleus.application.nativeDistributions.packageName) {
        "compose.desktop.application.nativeDistributions.packageName must not be null!"
    }

val distributableAppArchiveDir: Provider<Directory> =
    project.layout.buildDirectory.dir("dist/archives")

fun AbstractArchiveTask.fromAppImagePath() {
    from(tasks.named("createReleaseDistributable"))
    destinationDirectory.set(distributableAppArchiveDir)
}

/**
 * gradle 9 removes file permissions and timestamp by default in archive tasks!. but we want them!
 */
fun AbstractArchiveTask.preserveFileAttributes() {
    // Make file order based on the file system
    isReproducibleFileOrder = false
    // Use file timestamps from the file system
    isPreserveFileTimestamps = true
    // Use permissions from the file system
    useFileSystemPermissions()
}

val createDistributableAppArchiveTar = tasks.register("createDistributableAppArchiveTar", Tar::class) {
    dependsOn(postReleaseDistributable)
    preserveFileAttributes()
    archiveFileName.set("app.tar.gz")
    compression = Compression.GZIP
    fromAppImagePath()
}
val createDistributableAppArchiveZip = tasks.register("createDistributableAppArchiveZip", Zip::class) {
    dependsOn(postReleaseDistributable)
    preserveFileAttributes()
    archiveFileName.set("app.zip")
    fromAppImagePath()
}
val createDistributableAppArchive = tasks.register("createDistributableAppArchive") {
    when (Platform.getCurrentPlatform()) {
        Platform.Desktop.Linux,
        Platform.Desktop.MacOS -> dependsOn(createDistributableAppArchiveTar)

        Platform.Desktop.Windows -> dependsOn(createDistributableAppArchiveZip)
        Platform.Android -> error("this task is used for desktop only")
    }
}

tasks.register(CiUtils.getCreateBinaryFolderForCiTaskName()) {
    if (installerPlugin.isThisPlatformSupported()) {
        dependsOn(installerPlugin.createInstallerTask)
        inputs.dir(installerPlugin.outputFolder)
    }
    dependsOn(createDistributableAppArchive)
    inputs.property("appVersion", getAppVersionString())
    inputs.dir(distributableAppArchiveDir)
    outputs.dir(ciDir.binariesDir)
    doLast {
        val output = ciDir.binariesDir.get().asFile
        val packageName = appPackageNameByComposePlugin

        if (installerPlugin.isThisPlatformSupported()) {
            val targets = installerPlugin.getCreatedInstallerTargetFormats()
            for (target in targets) {
                CiUtils.movePackagedAndCreateSignature(
                    appVersion = getAppVersion(),
                    packageName = packageName,
                    target = target,
                    basePackagedAppsDir = installerPlugin.outputFolder.get().asFile,
                    outputDir = output,
                )
            }
            logger.lifecycle("app packages for '${targets.joinToString(", ") { it.name }}' written in $output using the installer plugin")
        }
        val appArchiveDistributableDir = distributableAppArchiveDir.get().asFile
        CiUtils.copyAndHashToDestination(
            distributableAppArchiveDir.get().asFile.resolve(
                CiUtils.getFileOfDistributedArchivedTarget(
                    appArchiveDistributableDir,
                )
            ),
            output,
            CiUtils.getTargetFileName(
                packageName,
                getAppVersion(),
                null, // this is not an installer (it will be automatically converted to current os name
                Arch.getCurrentArch().name
            )
        )
        logger.lifecycle("distributable app archive written in ${output}")
    }
}
// ======= end of GitHub action stuff
