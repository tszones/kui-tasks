# Kui Tasks

A cross-platform to-do & list app built with [Kui](https://kui.tszones.com) (Kotlin Multiplatform + Compose Multiplatform).

Android first. The local task list runs on Android and desktop. The sync client is available for integration.

## Run locally

Use JDK 17 and Android SDK 35. Set `ANDROID_HOME` or set `sdk.dir` in an untracked `local.properties` file.

```sh
./gradlew :composeApp:assembleDebug
./gradlew :composeApp:desktopTest
./gradlew :composeApp:run
```

The APK is at `composeApp/build/outputs/apk/debug/composeApp-debug.apk`. See [architecture and sync protocol](docs/architecture.md) for the shared API and storage format.
