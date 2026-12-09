# LineageOS Taskbar Enabler

An Xposed module for enabling Trebuchet's native taskbar on LineageOS phones in gesture navigation. The module starts disabled. Its launcher hook keeps the normal phone profile and global display configuration.

The initial target is the Android 17 LineageOS 24.0 build on Galaga with Vector and modern libxposed API 101 support. See the [device analysis](docs/ANALYSIS.md) and [test results](docs/TEST_RESULTS.md) for verification status.

## Build

Use JDK 17 or later, Android SDK platform 36, and Build Tools 36.0.0. Set `ANDROID_HOME` to the SDK directory.

```sh
./gradlew assembleDebug --max-workers=2
```

The signed debug build is written to `app/build/outputs/apk/debug/app-debug.apk`. The module is Java and its settings use Android Views. The only packaged library specific to Xposed is the published libxposed service with its transitive dependencies. The app uses the framework's local preferences and logs.

## Install and use

1. Install the debug APK and enable LineageOS Taskbar Enabler in Vector or the compatible Xposed manager. Select Trebuchet (`com.android.launcher3`) as the scope.
2. Open LineageOS Taskbar Enabler and check for a connected Xposed service. If the app was already running when you enabled the module, force stop and reopen the settings app to receive the Vector connection. Turn on **Enable Taskbar**.
3. Use **Restart Launcher** to open Trebuchet's app info, force stop it, then press Home. Where Android disables Force stop in app info, ADB can restart the verified launcher package.

```sh
adb shell am force-stop com.android.launcher3
adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME -n com.android.launcher3/.uioverrides.QuickstepLauncher
```

In supported apps, Trebuchet uses its native taskbar. The module defaults to pinned mode until you choose a mode through Trebuchet’s **Always show taskbar** toggle. The gesture pill can stay hidden. The taskbar can show additional dock items when the native touch targets fit the available width.

In apps, tap the taskbar divider to hide it, or swipe a short distance up from the bottom edge to reveal it. The divider's long press still opens Trebuchet's native mode menu. **Automatically hide taskbar** controls the native timeout. Set **Auto-hide timeout** to 1–300 seconds. Android can extend your chosen delay for accessibility. Turning it off keeps the bar visible until you hide it or Android needs to stash it. **Transparent taskbar** clears the native background while preserving its layout and insets. Restart Trebuchet after changing the module settings. **View Local Logs** shows settings activity. Open the Xposed framework log and look for `LineageTaskbar` to see hook status.

## Recovery

To return to the original taskbar behavior, switch **Enable Taskbar** off and restart Trebuchet. If Trebuchet is unstable, disable the module in the Xposed manager before restarting the launcher again. The manager may need a fresh launcher process to remove existing hooks. If the manager cannot be reached, uninstall the module through Android Settings or via ADB, then restart Trebuchet using the commands above.

```sh
adb uninstall io.github.lineagetaskbar.enabler
```

Use the existing framework recovery procedure if the device prevents access to Settings or the manager. Keep launcher app data intact. A reboot should be performed only with explicit approval during testing.

## License and attribution

GPL-3.0-only. The project adapts the native taskbar enablement approach and Xposed entry point structure from Pixel Taskbar Enabler by beymans-code (GPLv3). Trebuchet, Frameworks Base and libxposed were consulted as implementation references. See [LICENSE](LICENSE) and the [upstream project](https://github.com/beymans-code/pixel-taskbar-enabler).
