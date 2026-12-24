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
- **Desktop keyboard-first:** `Ctrl+N` opens quick add, `Ctrl+F` focuses search, `Ctrl+1` through `Ctrl+5` switch between Today, next 7 days, Calendar, Lists, and Search, `Enter` adds and `Shift+Enter` inserts a newline in quick add, `Ctrl+Enter` completes/uncompletes the open task, `Ctrl+Z` undoes the last completion or deletion, `Esc` closes overlays or clears search, and `F1` opens the shortcut list. Text editing keeps its own undo and letter keys while `Ctrl+N`/`Ctrl+F` still work inside fields.
- **Desktop tray and reminders:** a system tray icon with show/hide, quick add, and quit; closing the window can minimize to the tray (enabled by default when a tray is available), while `Ctrl+Q` and tray quit always exit. Desktop reminders fire at `remindAt` through `TrayIcon.displayMessage`, Linux `notify-send`, or an in-app toast with the window brought forward; overdue reminders are shown once on startup and persisted in `~/.kui-tasks/reminders.json`.
- **Desktop import, export, and drag-and-drop:** Settings exports a versioned JSON backup or a grouped Markdown checklist and imports JSON by merging task/list IDs with `updatedAt` (local newer tasks and local settings/sync binding are preserved). Dropping `.json`, `.md`/`.txt` files, or plain text on the window imports them; text lines use the quick-add parser, blank lines are skipped, and each drop is capped at 50 tasks. A simple drop hint appears while dragging. Task menus also copy the title.

## Screenshots

0.2.0 uses Kui's neutral colors, type scale, spacing, surfaces and Lucide-style icons throughout. Phones have generous task rows and a persistent composer; larger screens gain a sidebar, a two-column calendar/agenda, a grid of lists and denser desktop controls. All images below are actual app captures using sample tasks.

Android API 35 emulator, about 390dp wide:

| Today | Task details | Calendar |
| --- | --- | --- |
| ![Today](docs/screenshots/android-today.png) | ![Task details](docs/screenshots/android-task-details.png) | ![Calendar](docs/screenshots/android-calendar.png) |

| Lists | Settings | Dark appearance |
| --- | --- | --- |
| ![Lists](docs/screenshots/android-lists.png) | ![Settings](docs/screenshots/android-settings.png) | ![Dark appearance](docs/screenshots/android-today-dark.png) |

Linux desktop, 1280 × 900:

![Desktop Today](docs/screenshots/desktop-today.png)

| Calendar and agenda | Dark settings |
| --- | --- |
| ![Desktop calendar](docs/screenshots/desktop-calendar.png) | ![Dark settings](docs/screenshots/desktop-settings-dark.png) |

Android tablet layout, API 35 emulator at 720dp:

| Upcoming | Task details |
| --- | --- |
| ![Tablet upcoming](docs/screenshots/android-tablet-upcoming.png) | ![Tablet task details](docs/screenshots/android-tablet-task-details.png) |

See the [visual review](docs/visual-review-0.2.0.md) for the ten original issues, iteration notes, narrow-screen and dark captures, and [before images](docs/screenshots/before-0.2.0/).

## Quick start

Use **JDK 17** and, for Android builds, **Android SDK Platform 35**. Set `ANDROID_HOME` or put `sdk.dir=/path/to/Android/Sdk` in an untracked `local.properties` file. The Gradle wrapper is included.

### Android

```sh
./gradlew :composeApp:assembleDebug
adb install -r -t composeApp/build/outputs/apk/debug/composeApp-debug.apk
adb shell am start -n dev.kui.tasks/.MainActivity
```

Android 8.0 / API 26 or newer is required. The [v0.2.0 release](https://github.com/tszones/kui-tasks/releases/tag/v0.2.0) includes `KuiTasks-0.2.0-android-debug.apk`, signed with a development key for sideloading. Device installation policies may require confirmation on the device.

### Desktop

Download the installer for your platform from the [v0.2.0 release](https://github.com/tszones/kui-tasks/releases/tag/v0.2.0):

- Linux x64: `KuiTasks-0.2.0-linux-x64.deb`
- Windows x64: `KuiTasks-0.2.0-windows-x64.msi`
- macOS x64 (Intel): `KuiTasks-0.2.0-macos-x64.dmg`
- macOS arm64 (Apple silicon): `KuiTasks-0.2.0-macos-arm64.dmg`

The installers bundle a Java 17 runtime, so Java does not need to be installed separately.

- Linux: `sudo apt install ./KuiTasks-0.2.0-linux-x64.deb` (or `sudo dpkg -i KuiTasks-0.2.0-linux-x64.deb`), then launch KuiTasks from the applications menu.
- Windows: double-click the `.msi` and launch KuiTasks from the Start menu.
- macOS: open the `.dmg`, drag KuiTasks to Applications, and launch it.

The v0.2.0 installers are **unsigned and not notarized**:

- **macOS:** Gatekeeper blocks the first launch. Right-click the app and choose **Open**, or allow it under System Settings → Privacy & Security → Open Anyway. If the app still cannot start, remove the quarantine flag: `xattr -dr com.apple.quarantine /Applications/KuiTasks.app`.
- **Windows:** SmartScreen may show "Windows protected your PC". Choose **More info** → **Run anyway**. The MSI installs per user and does not require administrator rights.
- **Linux:** the `.deb` is not signed by a repository. `apt install` may ask for confirmation; after a plain `dpkg -i`, run `sudo apt-get -f install` if dependencies are missing.

Alternatively, run the app from source:

```sh
./gradlew :composeApp:run
```

GitHub Actions builds the desktop installers and the Android debug APK (`.github/workflows/release.yml`); releases publish only those native installers and the APK. Build the installer for your current OS with:

```sh
./gradlew :composeApp:packageDistributionForCurrentOS
# composeApp/build/compose/binaries/main/{deb,msi,dmg}/
```

Linux x64 was interactively validated for this release: the `.deb` was inspected, extracted, and its launcher and the jpackage app image were started under Xvfb, including the custom Kui title bar, `F11` maximize, and `Ctrl+Q` quit. The Windows and macOS installers are built by CI only and have not been installed or interactively validated; iOS has not been validated. See [0.2.0 validation](docs/VALIDATION.md#v020-visual-refresh-validation).

### Desktop shortcuts

| Shortcut | Action |
| --- | --- |
| `Ctrl+N` | Focus quick add (navigates to Today when the current page has no quick add) |
| `Ctrl+F` | Open Search and focus the search field |
| `Ctrl+1` | Today |
| `Ctrl+2` | Next 7 days |
| `Ctrl+3` | Calendar |
| `Ctrl+4` | Lists |
| `Ctrl+5` | Search |
| `Esc` | Close the open dialog/sheet, close shortcuts, or clear search |
| `Enter` | Add the quick-add task |
| `Shift+Enter` | Insert a newline in quick add |
| `Ctrl+Enter` | Complete or uncomplete the task in the open task details |
| `Ctrl+Z` | Undo the last completion or deletion (text fields keep text undo) |
| `F1` | Open the shortcut list |
| `F11` | Maximize or restore the window |
| `Ctrl+Q` | Quit (does not minimize to tray) |

The same shortcut list is available from **Settings → Shortcuts → View shortcuts** (`设置 → 快捷键 → 查看快捷键`). Desktop-only settings (close to tray, reminder status, backup export/import) appear in the Settings desktop section; when the system tray is unavailable, the app states that clearly, closes normally, and still uses in-app reminder fallbacks. Exported JSON backups include the sync code and all tasks, so store them safely; importing does not replace the local sync binding or theme.

### Sync

Open Settings (`设置`) on the first device and choose Create sync code (`创建同步码`). Enter the same code on the second device and choose Bind (`绑定`). Binding merges local tasks with the account. A bound app syncs on startup and uploads changes after a short delay; use Sync now (`立即同步`) to fetch changes on an already open second device.

The default API is **https://tasks.tszones.com**. A code grants access to its tasks, so keep it private; code recovery and rotation are not available in this release. Desktop state, including the code, is stored in `~/.kui-tasks/state.json`; window geometry is in `window.json` and fired reminder keys are in `reminders.json`.

For local backend development and Cloudflare Worker + D1 deployment, see [server/README.md](server/README.md).

## Architecture and validation

The shared Kotlin module contains the task store, date parser, sync client, desktop transfer/reminder logic, and Kui interface. Android provides local storage, reminder alarms, and widgets; desktop provides atomic file storage, the window shell, shortcuts, tray integration, reminder delivery, and import/export/drag-and-drop. The backend is a Cloudflare Worker with D1 storage and timestamp-based conflict resolution.

- [Architecture, persistence, and sync protocol](docs/architecture.md)
- [UI behavior](docs/ui.md)
- [Release acceptance results and limitations](docs/VALIDATION.md)
- [0.2.0 visual decisions and screenshot review](docs/visual-review-0.2.0.md)
- [Backend deployment and validation](server/VALIDATION.md)

Reproduce the clean Android build and shared/JVM tests:

```sh
./gradlew clean :composeApp:assembleDebug :composeApp:desktopTest :composeApp:testDebugUnitTest
```

The v0.1.0/v0.1.1 release records passed **41 client tests** and **17 production API checks**, plus interactive Linux desktop, API 35 Android emulator, and Huawei MatePad hardware checks. Version 0.2.0 passes **60 client tests** (`desktopTest`) and **37 Android unit tests** (`testDebugUnitTest`, the shared suite on Android's JVM target), including shortcut mapping, reminder scheduling/deduplication, import merge, Markdown export, drag-and-drop handlers, and undo. See [desktop capabilities validation](docs/VALIDATION.md#desktop-capabilities-validation-post-v011) for the Linux Xvfb checks and remaining untested paths (real system tray, OS notification click-through, native file dialog, real external drag gesture, Windows/macOS interactive runs). Repeat rules are stored but do not generate recurring tasks, and Android share-to-app import is not implemented.

## Built with Kui

[Kui](https://kui.tszones.com) supplies the Compose components and visual system. Components are checked into the repository and tracked in `.kui/`; see [Kui's license](docs/licenses/kui.txt) and [icon license](docs/licenses/lucide.txt).

## License

[MIT](LICENSE).
