# LineageOS Taskbar Enabler

LineageOS Taskbar Enabler is an Xposed module that brings Trebuchet’s native taskbar to compatible LineageOS phones in gesture navigation. It was developed to make the launcher’s existing taskbar available in apps while preserving the phone’s Home layout, gesture-pill preference and global display configuration. Version **0.2.1 (Alpha v2)** is the current development build.

## Features

- **Enable Taskbar** activates Trebuchet’s built-in taskbar. The module starts disabled and uses a private taskbar profile so the launcher grid and dock retain their normal phone layout.
- **Hide and reveal** by tapping the taskbar divider to hide the bar in an app and swiping slightly up from the bottom edge to reveal it, including with the gesture pill hidden.
- **Native taskbar modes** start in pinned mode when Trebuchet has no saved choice. Long-press the divider to open Trebuchet’s **Always show taskbar** menu. Trebuchet remembers the choice.
- **Automatically hide taskbar** enables the native idle timeout. The delay defaults to five seconds and can be set from 1 to 300 seconds. Android can extend it for accessibility. With auto-hide off, manual hiding and native system-driven stashing still apply.
- **Transparent taskbar** clears the native background while keeping the icons, layout and touch targets. Trebuchet still reserves space in apps while the bar is visible.
- **Dock icon capacity** uses the available width and native touch-target size. The number of displayed apps can vary with the dock contents, controls and cutouts.

![LineageOS Taskbar Enabler 0.2.1 settings with Vector API 102 connected, taskbar enabled, auto-hide at five seconds and transparency enabled](docs/screenshots/module-settings.png)

The taskbar screenshots below are from the 0.2.0 device verification. The first shows the native background and the second shows the transparent setting. App icons are masked for privacy.

![Native taskbar with its default light background and the hide divider visible](docs/screenshots/taskbar-native-background.png)
![Native taskbar with its background transparent and the hide divider visible](docs/screenshots/taskbar-transparent-background.png)

## Requirements

| Component | Verified setup |
| --- | --- |
| Device | Physical Galaga phone, ARM64 (`arm64-v8a`) |
| Android and ROM | Android 17 (SDK 37), unofficial LineageOS 24.0 build for Galaga |
| Launcher | ROM-supplied Trebuchet Quickstep (`com.android.launcher3/.uioverrides.QuickstepLauncher`) as the default Home app |
| Navigation | Gesture navigation, tested with the gesture pill hidden |
| Root and framework | Rooted device with KernelSU and Vector reporting modern libxposed API 102 |
| Scope and permissions | Trebuchet (`com.android.launcher3`) only. The APK requests zero Android permissions. Root is needed by the tested framework, and the module settings app does not request superuser access. |

The runtime hooks are restricted to SDK 37 and check Trebuchet’s internal classes and methods. Other SDK 37 LineageOS builds, devices, architectures, and modern Xposed or LSPosed setups that support libxposed API 101 and framework remote preferences remain untested. Legacy Xposed API 82, other Android versions and other launchers are unsupported. The APK’s minimum install SDK is 36, but its hooks require SDK 37. See the [device test matrix](docs/TEST_RESULTS.md).

## Installation

1. Confirm that your phone meets the requirements, Trebuchet is your default Home app, gesture navigation is enabled, and Vector is working on the rooted device.
2. [Build the APK](#build-from-source) or obtain a trusted build of this project. Open the APK on your phone and follow Android’s installation prompts.
3. In Vector, enable **LineageOS Taskbar Enabler** and select **Trebuchet** (`com.android.launcher3`) as its only scope.
4. Open the module app and check that it shows **Xposed connected**. If it was already open when you enabled the module, force stop and reopen the settings app so Vector can reconnect. If the app reports a missing scope, correct it in Vector.
5. Turn on **Enable Taskbar** and choose the auto-hide, timeout and transparency settings you want. Use **Restart Launcher** → **Open App Info** → **Force stop**, then press Home to start a fresh Trebuchet process. Repeat the launcher restart after changing module settings.
6. Open an ordinary app and swipe slightly up from the bottom edge to reveal the taskbar. Tap the divider to hide it. If it never appears, check the scope and look for the `LineageTaskbar` tag in Vector’s logs.

If **Force stop** is unavailable in Trebuchet’s app info, use USB debugging on a trusted computer. These commands target the verified Trebuchet package and Home activity.

```sh
adb shell am force-stop com.android.launcher3
adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME -n com.android.launcher3/.uioverrides.QuickstepLauncher
```

## Uninstallation and recovery

- To restore stock behavior, turn off **Enable Taskbar** and restart Trebuchet as above. The switch applies when Trebuchet next starts. The stock phone profile and taskbar state returned after a fresh launcher session on the tested device.
- If Trebuchet crashes or still shows the taskbar, disable the module in Vector and start a fresh Trebuchet process. Existing hooks can remain active in the old process until it exits.
- To uninstall, remove **LineageOS Taskbar Enabler** in Android Settings and restart Trebuchet. If the launcher is unstable and the manager is inaccessible, an already authorized ADB connection can remove the module with `adb uninstall io.github.lineagetaskbar.enabler`. Then restart Trebuchet using the commands above.
- On 0.3.1, uninstalling and starting a fresh launcher process restored the ROM’s behavior on Galaga. The installed module also loaded after a separate reboot. Crash-loop recovery remains untested. Keep Trebuchet’s app data intact. Trebuchet itself saves choices made in its native **Always show taskbar** menu, and recovery leaves that preference intact.

## Build from source

Use **JDK 17** or a compatible newer JDK. The build was verified with JDK 21. Install Android SDK Platform **36** and Build Tools **36.0.0**, and set `ANDROID_HOME` to the Android SDK. Install SDK Platform-Tools if you need ADB. The checked-in Gradle Wrapper pins **Gradle 8.13** and its distribution SHA-256. The project uses Android Gradle Plugin **8.13.2**. A fresh build requires access to the wrapper distribution and the project’s Gradle repositories. Run these commands from a local checkout or clone the branch once it is published.

```sh
git clone --branch alpha_v2 https://github.com/aljozy/lineage_taskbar.git
cd lineage_taskbar
./gradlew --max-workers=2 --no-parallel assembleDebug
```

The debug-signed module is generated at `app/build/outputs/apk/debug/app-debug.apk`. For host checks, run `./gradlew --max-workers=2 --no-parallel testDebugUnitTest lintDebug`. Device checks are recorded separately in [TEST_RESULTS.md](docs/TEST_RESULTS.md).

## Known issues

- A hidden pinned bar once left a bottom gap in Flow. A pinned-mode retest confirmed the inset was removed after hiding. In Alpha v3, restoring native transient inset sizing resolved the reproduced Flow 3.0.5 portrait crash when switching back after a reveal. See the device results for the tested modes and transitions.
- A reported Gallery toolbar shift remains unconfirmed. The tested Gallery and Aves screens had no bottom taskbar reservation.
- Rotation, the keyboard, full dark-theme readability, a fresh reinstall, and reboot recovery still need coverage. See [TEST_RESULTS.md](docs/TEST_RESULTS.md) for individual results.

## Privacy

The APK requests no Android permissions, including Internet access. The module code contains no telemetry, analytics, third-party trackers, Google services or external data collection. Its settings use framework-managed shared preferences through local Binder calls. **View Local Logs** shows recent in-memory settings events, also written to Android logcat. Launcher hook diagnostics are available locally under the `LineageTaskbar` tag in the Xposed manager. These statements cover the module and its bundled dependencies.

## Credits and acknowledgements

| Repository | Owner or maintainer | License | Use in this project |
| --- | --- | --- | --- |
| [Pixel Taskbar Enabler](https://github.com/beymans-code/pixel-taskbar-enabler) | Beyman Lopez (`beymans-code`) | GPL-3.0 | Taskbar enablement and modern Xposed entry-point design adapted for Trebuchet. |
| [Trebuchet](https://github.com/LineageOS/android_packages_apps_Trebuchet) | LineageOS, based on Android Open Source Project Launcher3 | Apache-2.0 in the taskbar sources examined | Read-only launcher and taskbar reference. |
| [Android Frameworks Base](https://github.com/LineageOS/android_frameworks_base) | LineageOS fork of the Android Open Source Project | Apache-2.0 for the Android sources examined | Read-only SystemUI and insets reference. |
| [libxposed API](https://github.com/libxposed/api) and [JingMatrix’s API checkout](https://github.com/JingMatrix/libxposed-api) | libxposed upstream and JingMatrix’s separate checkout | Apache-2.0 | The published API is compile-only. JingMatrix’s repository was studied for the modern API contract. |
| [libxposed Service](https://github.com/libxposed/service) | libxposed | Apache-2.0 | Published service and interface bundled for local framework preferences. |
| [Vector](https://github.com/JingMatrix/Vector) | JingMatrix and Vector contributors. Vector credits LSPosed and EdXposed as upstream sources. | GPL-3.0 | Tested Xposed runtime and release-notes reference. The framework is installed separately. |
| [Kotlin](https://github.com/JetBrains/kotlin) and [JetBrains Java Annotations](https://github.com/JetBrains/java-annotations) | JetBrains and contributors | Apache-2.0 | Transitive dependencies resolved through libxposed Service. |
| [JADX](https://github.com/skylot/jadx) | `skylot` and contributors | Apache-2.0 | Analysis tool used to verify the installed Trebuchet APK. |
| [KernelSU](https://github.com/tiann/KernelSU) | `tiann` and contributors | GPL-3.0 | Root environment on the test device. |
| [Android Gradle Plugin](https://android.googlesource.com/platform/tools/base/) | Android Open Source Project | Apache-2.0 | Build dependency. |
| [Gradle](https://github.com/gradle/gradle) | Gradle and contributors | Apache-2.0 | Build tool. Wrapper scripts and bootstrap JAR are checked in. |

Pixel Taskbar Enabler credits [PixelXpert](https://github.com/siavash79/PixelXpert) by `siavash79` and `ElTifo`, [XposedBridge](https://github.com/rovo89/XposedBridge) by `rovo89`, and [LSPosed](https://github.com/LSPosed/LSPosed) by the LSPosed team. These are upstream acknowledgements. The license for the historic XposedBridge repository could not be verified from its published metadata. The project’s directly consulted revisions are recorded in [ANALYSIS.md](docs/ANALYSIS.md).

## License

Project code is licensed under [GPL-3.0-only](LICENSE). Separately licensed dependencies and tools retain their upstream licenses. See the [Apache License 2.0](docs/licenses/Apache-2.0.txt) for the Apache-licensed components listed above.
