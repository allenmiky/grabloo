
plugins {
    id(MyPlugins.kotlinMultiplatform)
    id(Plugins.Kotlin.serialization)
    id(Plugins.Android.multiplatformLibrary)
}
kotlin {
    jvm("desktop")
    android {
        compileSdk = libs.versions.androidCompileSdk.get().toInt()
        namespace = "ir.amirab.downloader.core"
        minSdk = 26
    }
    sourceSets {
        commonMain {
            dependencies {
                implementation(libs.kotlin.stdlib)
                implementation(libs.kotlin.serialization.json)
                implementation(libs.kotlin.datetime)
                implementation(libs.kotlin.coroutines.core)
                api(libs.okio.okio)
                api(libs.okhttp.okhttp)
                api(libs.okhttp.coroutines)
                implementation(project(":shared:utils"))
                api("io.lindstrom:m3u8-parser:0.29")
                api("org.libtorrent4j:libtorrent4j:2.1.0-35")
            }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        val desktopMain by getting {
            dependencies {
                implementation("org.libtorrent4j:libtorrent4j-linux:2.1.0-35")
                implementation("org.libtorrent4j:libtorrent4j-windows:2.1.0-35")
                implementation("org.libtorrent4j:libtorrent4j-macos:2.1.0-35")
            }
        }
        val androidMain by getting {
            dependencies {
                implementation("org.libtorrent4j:libtorrent4j-android-arm64:2.1.0-35")
                implementation("org.libtorrent4j:libtorrent4j-android-arm:2.1.0-35")
                implementation("org.libtorrent4j:libtorrent4j-android-x86_64:2.1.0-35")
            }
        }
    }
}
