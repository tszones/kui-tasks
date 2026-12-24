# Kui Tasks validation records

## v0.1.1 desktop package validation

Validated on **2026-12-24 UTC** on Linux x64 with OpenJDK **17.0.21.1** and Xvfb.

Build commands:

```sh
./gradlew :composeApp:packageDistributionForCurrentOS --no-daemon
./gradlew :composeApp:createDistributable --no-daemon
./gradlew :composeApp:desktopTest --no-daemon
```

Result: **BUILD SUCCESSFUL** for all three commands, and all **41 desktop/shared tests** passed (QuickAddParserTest 23, SyncMergeTest 5, SyncControllerTest 2, SyncClientTest 2, TaskPageTest 3, TaskStoreTest 6).

Artifacts produced locally:

- `composeApp/build/compose/binaries/main/deb/kui-tasks_0.1.1-1_amd64.deb` (about 54 MB).
- `composeApp/build/compose/binaries/main/app/KuiTasks/` (the jpackage app image used by the installer).

Release contents: the v0.1.1 release publishes only the native desktop installers (Linux `.deb`, Windows `.msi`, macOS x64/arm64 `.dmg`), the Android debug APK, and `SHA256SUMS` covering those five files. Desktop JARs are not published; the JAR assets that were initially attached to v0.1.1 were removed, and the release workflow no longer builds or uploads them. A desktop uber JAR was still built locally during acceptance; it is not a release artifact.

Linux package checks:

- `dpkg-deb -I` reports `Package: kui-tasks`, `Version: 0.1.1-1`, `Architecture: amd64`, maintainer, description, installed size, and the jpackage runtime dependencies (`libgl1`, X11, fontconfig, etc.).
- `dpkg-deb -c` lists the launcher at `/opt/kui-tasks/bin/KuiTasks`, the application JARs and Skiko native library at `/opt/kui-tasks/lib/app/`, the bundled runtime at `/opt/kui-tasks/lib/runtime/`, the desktop entry with an icon, and `/opt/kui-tasks/share/doc/copyright`.
- The bundled runtime module list is `java.base`, `java.datatransfer`, `java.xml`, `java.prefs`, `java.desktop`, `java.logging`, `java.security.sasl`, `java.naming`, `java.transaction.xa`, `java.sql`, `jdk.charsets`, `jdk.crypto.ec`, `jdk.unsupported`, and `jdk.zipfs`. The explicit `modules(...)` list adds naming, preferences, SQL, XML, zip filesystem, charset, and `jdk.unsupported` to the Compose defaults for Skiko and OkHttp/TLS.
- The `.deb` was extracted with `dpkg-deb -x` rather than installed system-wide; the extracted launcher was started under Xvfb and worked.

Interactive launch under Xvfb (**1280 × 900**, isolated `user.home`):

- The jpackage app image (`composeApp/build/compose/binaries/main/app/KuiTasks/bin/KuiTasks`) opened the `Kui Tasks` window at **1100 × 760** with the custom Kui title bar content, using its bundled runtime.
- Clicking into the window and pressing `F11` maximized it to **1280 × 900**, and `~/.kui-tasks/window.json` persisted `"maximized": true`.
- `Ctrl+Q` exited cleanly and the process terminated.
- The launcher extracted from the `.deb` (`/tmp/kt-deb-extract/opt/kui-tasks/bin/KuiTasks`) also opened the `Kui Tasks` window at 1100 × 760 under the same Xvfb display.
- Skiko logged the same Xvfb OpenGL fallback warning as the 0.1.0 JAR run; the window still rendered and accepted input.
- The task editing and sync flows from the 0.1.0 acceptance record were not repeated for the 0.1.1 installer; the application code change in this release is the version string only.

CI-only platforms and limitations:

- **Windows x64 MSI** and **macOS x64 / arm64 DMG** are built by GitHub Actions on the matching runners (`windows-latest`, `macos-26-intel`, `macos-15`). They have not been installed, launched, or interactively validated locally. The Windows MSI build relies on the runner's WiX Toolset (installed via Chocolatey if absent); macOS DMG uses the system `hdiutil` tools.
- The v0.1.1 installers are **unsigned and not notarized**. There is no Authenticode signature, Apple Developer ID signature, or notarization. macOS users may need Right-click → Open or `xattr -dr com.apple.quarantine /Applications/KuiTasks.app`; Windows users may need SmartScreen → More info → Run anyway. Linux has no signed repository package.
- The local `.deb` was not installed through `apt`/`dpkg` into the system; its contents were verified with `dpkg-deb` and by launching the extracted launcher and the app image.
- macOS bundle metadata uses version **1.0.1** because Compose rejects a macOS bundle version with major version 0; the release and all asset filenames remain **0.1.1**. The Windows MSI uses `0.1.1`.
- No interactive tests were run on macOS or Windows for this release.

---

# v0.1.0 acceptance record

Note: the v0.1.0 release published only desktop JARs and an APK. The GitHub release has since been removed because desktop users should install the native packages shipped from v0.1.1 onward; the v0.1.0 git tag and this acceptance record remain for history.

Validated on **2026-12-24 UTC**. Application code was built from `8291b18` (the UI and desktop shell merges); the release preparation changes documentation and screenshots only.

## Build and automated checks

Environment: Linux x64, OpenJDK **17.0.21.1**, Android SDK Platform 35.

```sh
./gradlew clean :composeApp:assembleDebug :composeApp:desktopTest :composeApp:packageUberJarForCurrentOS
```

Result: **BUILD SUCCESSFUL in 20s**, 51 actionable tasks executed. All **41 client tests** passed, with zero failures, errors, or skipped tests:

| Suite | Tests |
| --- | ---: |
| QuickAddParserTest | 23 |
| TaskStoreTest | 6 |
| SyncMergeTest | 5 |
| TaskPageTest | 3 |
| SyncClientTest | 2 |
| SyncControllerTest | 2 |

Artifacts:

- APK: `composeApp/build/outputs/apk/debug/composeApp-debug.apk` (about 11 MiB).
- Desktop: `composeApp/build/compose/jars/KuiTasks-linux-x64-0.1.0.jar` (about 37 MiB).
- Release copies: `KuiTasks-0.1.0-android-debug.apk` and `KuiTasks-0.1.0-linux-x64.jar`.
- The desktop JAR was actually launched with Java 17; it requires a separately installed Java runtime.

Production API regression command:

```sh
node server/test.mjs https://tasks.tszones.com
```

Result: **17 tests passed**. This includes account isolation, complete entity round trips, incremental changes, timestamp conflicts, deletion tombstones, late offline writes, concurrent requests, atomic invalid-input rejection, and payload limits. See [the backend validation record](../server/VALIDATION.md) for deployment and local quota testing.

## Interactive Linux desktop

Started an isolated Xvfb display at **1280 × 900**, then ran the release JAR with `-Duser.home=/tmp/kt-ui`. Mouse and keyboard actions used `xdotool`; captures used Pillow's X11 screenshot support. Xvfb logged a Skiko OpenGL context warning and successfully fell back to another renderer.

Verified by actual interaction and the saved state:

- Today opens with the sidebar and custom title bar; `F11` maximizes the window.
- Entering `Prepare launch checklist !3 #release` and pressing Return creates a dated task with high priority and a tag.
- Checkbox click completes it; it leaves Today and appears under Completed.
- Clicking another task opens details; notes and high priority save immediately.
- Adding `Verify persisted data after restart` creates a child with the correct parent ID.
- Upcoming, calendar, and tag search (`#qa`) show the expected tasks.
- A custom `Launch` list with a selected color and icon can be created.
- Settings opens; changing system appearance to light updates the interface. Dark appearance was also captured.
- `Ctrl+Q` exits; relaunch preserves tasks, completed state, child, priority, theme, and maximized window geometry.
- No application crash or unusable control was observed during these checks.

Committed, unretouched screenshots:

| Capture | Resolution |
| --- | --- |
| [Desktop Today](screenshots/desktop-today.png) | 1280 × 900 |
| [Desktop task details](screenshots/desktop-task-details.png) | 1280 × 900 |
| [Desktop calendar](screenshots/desktop-calendar.png) | 1280 × 900 |
| [Dark settings, unbound](screenshots/desktop-settings-dark.png) | 1280 × 900 |
| [Android Today after real sync](screenshots/android-today.png) | 1080 × 2400 |

## Real multi-client sync

Created a disposable account using `POST https://tasks.tszones.com/api/v1/account`. No mocked network client was used in this check. The test code is kept only in temporary local state, and bound settings screenshots are not committed.

1. Prepared `/tmp/kt-a/.kui-tasks/state.json` from the interactive desktop state: four full task entities (one completed parent, two pending parents, one child), the reserved inbox, the test sync code, and `lastSyncAt: 0`.
2. Started the actual desktop JAR as A. Startup automatic sync advanced its saved cursor to **1798079360401**. A separate production `POST /api/v1/sync` with `since: 0` returned all four task IDs.
3. Started B using `/tmp/kt-b` with the same sync code, the inbox, and **no tasks**. Its automatic startup sync advanced the saved cursor to **1798079380620**. All four entities matched A by ID, including notes, priority, parent ID, and completion state. Array order is intentionally not used for equality.
4. Added `Created on device B #sync` through B's quick-add UI. Automatic upload advanced B to **1798079419176**. Clicking Settings → Sync now in A pulled it; all five entities matched.
5. In B's actual details UI, changed `Review Android build` from high to medium priority. Deleted `Created on device B` using its menu and confirmation dialog. After B's delayed upload and A's manual sync, both files held the same five entities: four active tasks and one deletion tombstone. A cursor: **1798079557885**; B cursor: **1798079538852**.
6. Bound the API 35 Android emulator to the same code through Settings. It uploaded its three local tasks and custom `Mobile` list, and downloaded the desktop tasks. The saved Android state contained **eight task entities**, **two lists**, and cursor **1798079937070**. Desktop titles and the medium priority were visible in the Android UI.

This verifies automatic startup download, delayed upload after edits, manual reverse download, task metadata, completion, subtasks, custom lists, and deletion propagation against the live service. Already open devices currently require Sync now (or restarting) to fetch remote-only edits; there is no periodic pull.

## Android acceptance

### Huawei MatePad (real device)

Huawei MatePad **SCM-W09 / Android 10 / API 29**, serial `VNX9X19709000585`. The release APK (identical SHA-256 to `KuiTasks-0.1.0-android-debug.apk`) was installed on the device and launched; `pm path dev.kui.tasks` confirmed the package and `am start -n dev.kui.tasks/.MainActivity` resumed the main activity. Flows were driven with `adb shell input tap/text/keyevent` and checked from `screencap` captures:

- The tablet layout opens on Today with the navigation sidebar (Today, Inbox), quick-add bar, and task list; an existing task `Review tablet release` (due today 09:30) was listed.
- Typing `2026-12-25 9:00 pay rent !3 #home` into quick add and pressing Return created the task in the Inbox; the snackbar confirmed the add and the task appeared under **最近7天 → 明天** with `09:00`, the `#home` tag, and high priority. Chinese tokens were not typed through adb (no CJK IME injection); the ISO date and `!3` / `#home` tokens exercise the same parser branches on device.
- Tapping the checkbox on `Review tablet release` completed it and removed it from the active list.
- Tapping `pay rent` opened the task details pane showing due date `2026-12-25 09:00`, high priority, and tag `#home`.

Captures: [tablet Upcoming](screenshots/android-tablet-upcoming.png) and [tablet task details](screenshots/android-tablet-task-details.png) (1600 × 2560, unretouched).

### Android emulator (API 35)

A single **fin-test Android API 35 Google APIs x86_64 emulator** was started without a window using SwiftShader. Boot completed in under a minute; installing the same APK returned **Success**.

Verified in the emulator by taps, keyboard input, screenshots, and the actual app-private JSON obtained with `run-as`:

- Notification permission prompt appears and accepts Allow.
- Quick-add with Return creates `Android smoke test`; checkbox completion sets `completed: true`.
- A second task opens in the narrow-screen details sheet; selecting high priority saves `priority: 3`.
- Adding `Verify notification` saves a child with the correct parent ID.
- Creating the `Mobile` list succeeds.
- Settings opens; binding the disposable code triggers the real sync described above.
- Force-stop and launch preserve the stored tasks and settings.
- Android registers both static launcher shortcuts (`new_task`, `today`), confirmed through `dumpsys shortcut`; their distinct navigation behavior was not tested.
- A controlled reminder fixture was written into the debug app's private state after force-stop, with `remindAt: 1798079993123` (45 seconds ahead). On restart the real scheduler registered an RTC_WAKEUP alarm. The real receiver posted a `reminders` channel notification titled `Prepare mobile release` at **1798080027440**, confirmed by `dumpsys notification` and a notification-shade screenshot. This tests delivery through the OS using the saved reminder field; selecting the future reminder time through the date/time picker was not part of this fixture.

## Scope and remaining limits

- On the Huawei MatePad only the task layout, quick-add parsing, completion, and task details were exercised; launcher widget placement/interaction and vendor-specific notification delivery remain unverified on that hardware.
- Widget provider and reminder/shortcut integration are included in the APK; widget placement was not tested in the emulator or on the tablet.
- Repeat settings persist but do not create future task occurrences.
- Desktop reminders persist as data; there are no desktop OS reminder notifications.
- Share-to-app text import is not implemented.
- Light/dark/system themes are supported; an accent-color picker is not implemented.
- Windows, macOS, and iOS were not tested. The release desktop artifact is Linux x64 only.
- Sync code recovery/rotation, periodic remote polling, and account pagination remain outside this release. See [backend scope](../server/README.md#scope-and-operations) for service limits.

No client source fix was required during acceptance. The README and architecture documentation were corrected to describe the integrated UI, actual automatic/manual sync behavior, server change cursors, and platform limitations.
