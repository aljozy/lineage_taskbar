# Device test results

Target device and baseline are documented in [ANALYSIS.md](ANALYSIS.md).

## Debug build verification

- Gradle Wrapper 8.13 completed `:app:assembleDebug` with JDK 21, AGP 8.13.2, SDK 36 and Build Tools 36.0.0 using at most two workers. The build reused a temporary offline dependency cache. The SDK's embedded platform-tools directory was absent and ADB was available separately on the host.
- The signed APK is `app/build/outputs/apk/debug/app-debug.apk` (2,476,990 bytes). SHA-256 `562f1f61ea241eb343afa26c2e52172609859cfe7a10093c3a2a296502d9d2ff`. APK Signature Scheme v2 and ZIP alignment verified.
- APK metadata identifies `io.github.lineagetaskbar.enabler` version 0.1.1. Xposed metadata declares `TaskbarModule` as its entry point, API 101, and static scope limited to `com.android.launcher3`. The entry point is present in DEX. The Xposed hook API is compile-only.
- The packaged manifest requests zero Android permissions, including no Internet access. It contains the settings activity, HOME intent visibility query and libxposed's local Binder provider. The runtime dependency tree contains libxposed service and interface, Kotlin standard library, and JetBrains annotations.

## Physical device tests

On 0.1.0, Trebuchet logged `Launcher signature verified. Enable Taskbar is off.` after activation. Vector delivered the settings Binder after restarting the settings app, which reported API 102. With the switch on and Trebuchet restarted, the launcher logged `Enabled native taskbar availability on a phone profile.` In Android Settings, Quickstep selected `TaskbarUnstashInputConsumer` but the swipe finished with `FLAG_STASHED_IN_APP_AUTO` and the taskbar hidden. That behavior prompted the 0.1.1 transient gesture change.

| ID | Check | Result |
|---|---|---|
| TC-01 | Install APK | Passed. ADB reported Success and the module settings activity launched. |
| TC-02 | Original behavior with switch off | Passed. Vector loaded the module and the launcher profile still reported no app taskbar and zero taskbar height. |
| TC-03 | Enable native taskbar | Profile enabled on 0.1.0. Runtime logged the hook and reported `isTaskbarPresent:true` (201 px). |
| TC-04 | Access taskbar in an app | Failed on 0.1.0. Retest on 0.1.1 pending. |
| TC-05 | Launch an app from taskbar | Not tested |
| TC-06 | Return Home | Not tested |
| TC-07 | Open Recents | Not tested |
| TC-08 | Use gesture navigation | Not tested |
| TC-09 | Rotate device | Not tested |
| TC-10 | Lock and unlock | Not tested |
| TC-11 | Restart launcher and check preference | Not tested |
| TC-12 | Reboot and check for crash loops | Not tested |
| TC-13 | Disable taskbar and restore launcher behavior | Not tested |
| TC-14 | Compare display density | Passed on 0.1.0. Physical density 420 and size 1080 × 2392 before and after toggling. |
| TC-15 | Check unrelated app layouts | Not tested |
| TC-16 | Disable module and restore launcher behavior | Not tested |
| TC-17 | Inspect application insets | Not tested |
| TC-18 | Unsupported hooks preserve launcher behavior | Not tested |
