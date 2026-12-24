import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
}

val appVersion = "0.2.0"

version = appVersion

kotlin {
    jvmToolchain(17)
    androidTarget()
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.animation)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.okhttp)
        }
        androidMain.dependencies { implementation(libs.androidx.activity.compose) }
        val desktopMain by getting {
            dependencies { implementation(compose.desktop.currentOs) }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.ktor.client.mock)
        }
    }
}

android {
    namespace = "dev.kui.tasks"
    compileSdk = 35
    defaultConfig {
        applicationId = "dev.kui.tasks"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = appVersion
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

compose.desktop {
    application {
        mainClass = "dev.kui.tasks.MainKt"
        nativeDistributions {
            packageName = "KuiTasks"
            packageVersion = appVersion
            description = "Kui Tasks: an offline-first to-do and list app built with Kui"
            vendor = "tszones"
            copyright = "Copyright (c) 2026 tszones"
            // Compose 1.10.1 has no Tar.Gz target; Deb, Msi, and Dmg cover Linux, Windows, and macOS.
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            // The Compose plugin always links java.base, java.desktop, java.logging, and jdk.crypto.ec.
            // Add the modules needed by Skiko, OkHttp/TLS, and desktop file handling at runtime.
            modules(
                "java.naming",
                "java.prefs",
                "java.sql",
                "java.xml",
                "jdk.unsupported",
                "jdk.zipfs",
                "jdk.charsets",
            )
            macOS {
                // Compose validates the macOS bundle version as MAJOR[.MINOR][.PATCH] with MAJOR > 0,
                // so the 0.2.0 release uses a valid, increasing 1.2.0 bundle version on macOS.
                packageVersion = "1.2.0"
                packageBuildVersion = "1.2.0"
                bundleID = "dev.kui.tasks"
                minimumSystemVersion = "11.0"
                dockName = "Kui Tasks"
                appCategory = "public.app-category.productivity"
            }
            windows {
                menuGroup = "Kui Tasks"
                upgradeUuid = "b0d92c16-cb47-4dbf-bb7d-f3b84aaf84b4"
                shortcut = true
                perUserInstall = true
            }
            linux {
                packageName = "kui-tasks"
                menuGroup = "Office"
                shortcut = true
                appCategory = "Utility"
                appRelease = "1"
                debMaintainer = "zhengshiwork@outlook.com"
            }
        }
    }
}
