# Kui Tasks

An offline-first task and list app for Android and desktop, built with [Kui](https://kui.tszones.com), Kotlin Multiplatform, and Compose Multiplatform.

Plan today, organize projects, and bring your tasks to another device with a sync code. Your tasks stay on the device and remain available without a network connection. The current interface is in Chinese.

- **Today and next 7 days:** dated tasks, overdue work, and a monthly calendar.
- **Lists and task details:** custom lists, notes, subtasks, four priority levels, tags, search, and completed tasks.
- **Quick add:** Chinese date/time parsing, priorities, tags, and list hints. Try `明天 9:00 交房租 !高 #家 @生活`.
- **Sync codes:** create a code in Settings and enter it on another device. Automatic uploads after edits and manual sync use the hosted backend at [tasks.tszones.com](https://tasks.tszones.com).
- **Themes:** system, light, and dark appearance.
- **Android integration:** a home-screen widget, reminder notifications, and launcher shortcuts. Reminder dates can be edited in task details.
- **Desktop window:** a custom Kui title bar, sidebar, resizable window, saved window geometry, `F11` to maximize/restore, and `Ctrl+Q` to quit.

## Screenshots

Actual Linux desktop captures from the release acceptance run:

![Today view](docs/screenshots/desktop-today.png)

| Task details and subtasks | Calendar |
| --- | --- |
| ![Task details](docs/screenshots/desktop-task-details.png) | ![Calendar](docs/screenshots/desktop-calendar.png) |

| Dark appearance and settings | Android (API 35 emulator) |
| --- | --- |
| ![Settings in dark mode](docs/screenshots/desktop-settings-dark.png) | ![Android tasks](docs/screenshots/android-today.png) |

Android on a Huawei MatePad (real device):

| Upcoming | Task details |
| --- | --- |
| ![Tablet upcoming](docs/screenshots/android-tablet-upcoming.png) | ![Tablet task details](docs/screenshots/android-tablet-task-details.png) |

## Quick start

Use **JDK 17** and, for Android builds, **Android SDK Platform 35**. Set `ANDROID_HOME` or put `sdk.dir=/path/to/Android/Sdk` in an untracked `local.properties` file. The Gradle wrapper is included.

### Android

```sh
./gradlew :composeApp:assembleDebug
adb install -r -t composeApp/build/outputs/apk/debug/composeApp-debug.apk
adb shell am start -n dev.kui.tasks/.MainActivity
```

Android 8.0 / API 26 or newer is required. The [v0.1.1 release](https://github.com/tszones/kui-tasks/releases/tag/v0.1.1) includes `KuiTasks-0.1.1-android-debug.apk`, signed with a development key for sideloading. Device installation policies may require confirmation on the device.

### Desktop

Download the installer for your platform from the [v0.1.1 release](https://github.com/tszones/kui-tasks/releases/tag/v0.1.1):

- Linux x64: `KuiTasks-0.1.1-linux-x64.deb`
- Windows x64: `KuiTasks-0.1.1-windows-x64.msi`
- macOS x64 (Intel): `KuiTasks-0.1.1-macos-x64.dmg`
- macOS arm64 (Apple silicon): `KuiTasks-0.1.1-macos-arm64.dmg`

The installers bundle a Java 17 runtime, so Java does not need to be installed separately.

- Linux: `sudo apt install ./KuiTasks-0.1.1-linux-x64.deb` (or `sudo dpkg -i KuiTasks-0.1.1-linux-x64.deb`), then launch KuiTasks from the applications menu.
- Windows: double-click the `.msi` and launch KuiTasks from the Start menu.
- macOS: open the `.dmg`, drag KuiTasks to Applications, and launch it.

The v0.1.1 installers are **unsigned and not notarized**:

- **macOS:** Gatekeeper blocks the first launch. Right-click the app and choose **Open**, or allow it under System Settings → Privacy & Security → Open Anyway. If the app still cannot start, remove the quarantine flag: `xattr -dr com.apple.quarantine /Applications/KuiTasks.app`.
- **Windows:** SmartScreen may show "Windows protected your PC". Choose **More info** → **Run anyway**. The MSI installs per user and does not require administrator rights.
- **Linux:** the `.deb` is not signed by a repository. `apt install` may ask for confirmation; after a plain `dpkg -i`, run `sudo apt-get -f install` if dependencies are missing.

Alternatively, run the app from source:

```sh
./gradlew :composeApp:run
```

Or download the desktop JAR for your platform from the same release and run it with Java 17 or newer:

- Linux x64: `KuiTasks-0.1.1-linux-x64.jar`
- Windows x64: `KuiTasks-0.1.1-windows-x64.jar`
- macOS x64 (Intel): `KuiTasks-0.1.1-macos-x64.jar`
- macOS arm64 (Apple silicon): `KuiTasks-0.1.1-macos-arm64.jar`

```sh
java -jar KuiTasks-0.1.1-linux-x64.jar
```

Each JAR includes application dependencies and native libraries for its platform; Java must be installed separately. GitHub Actions builds all desktop platforms and the Android debug APK (`.github/workflows/release.yml`). Build a desktop JAR or the native installer for your current OS with:

```sh
./gradlew :composeApp:packageUberJarForCurrentOS
# composeApp/build/compose/jars/

./gradlew :composeApp:packageDistributionForCurrentOS
# composeApp/build/compose/binaries/main/{deb,msi,dmg}/
```

Linux x64 was interactively validated for this release: the `.deb` was inspected, extracted, and its launcher and the jpackage app image were started under Xvfb, including the custom Kui title bar, `F11` maximize, and `Ctrl+Q` quit. The Windows and macOS installers and JARs are built by CI only and have not been installed or interactively validated; iOS has not been validated. See [desktop package validation](docs/VALIDATION.md#v011-desktop-package-validation).

### Sync

Open Settings (`设置`) on the first device and choose Create sync code (`创建同步码`). Enter the same code on the second device and choose Bind (`绑定`). Binding merges local tasks with the account. A bound app syncs on startup and uploads changes after a short delay; use Sync now (`立即同步`) to fetch changes on an already open second device.

The default API is **https://tasks.tszones.com**. A code grants access to its tasks, so keep it private; code recovery and rotation are not available in this release. Desktop state, including the code, is stored in `~/.kui-tasks/state.json`.

For local backend development and Cloudflare Worker + D1 deployment, see [server/README.md](server/README.md).

## Architecture and validation

The shared Kotlin module contains the task store, date parser, sync client, and Kui interface. Android provides local storage, reminders, and widgets; desktop provides atomic file storage and the window shell. The backend is a Cloudflare Worker with D1 storage and timestamp-based conflict resolution.

- [Architecture, persistence, and sync protocol](docs/architecture.md)
- [UI behavior](docs/ui.md)
- [Release acceptance results and limitations](docs/VALIDATION.md)
- [Backend deployment and validation](server/VALIDATION.md)

Reproduce the clean Android build and shared/JVM tests:

```sh
./gradlew clean :composeApp:assembleDebug :composeApp:desktopTest
```

The release run passed **41 client tests** and **17 production API checks**, plus interactive Linux desktop, API 35 Android emulator, and Huawei MatePad hardware checks (quick-add parsing, completion, task details). Launcher widget placement and vendor-specific notification delivery were not exercised on the tablet. Repeat rules are stored but do not generate recurring tasks, desktop reminders do not emit OS notifications, and share-to-app import is not implemented.

## Built with Kui

[Kui](https://kui.tszones.com) supplies the Compose components and visual system. Components are checked into the repository and tracked in `.kui/`; see [Kui's license](docs/licenses/kui.txt) and [icon license](docs/licenses/lucide.txt).

## License

[MIT](LICENSE).
