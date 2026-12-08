# Device test results

Target device and baseline are documented in [ANALYSIS.md](ANALYSIS.md).

## Debug build verification

- Gradle Wrapper 8.13 completed `:app:assembleDebug` with JDK 21, AGP 8.13.2, SDK 36 and Build Tools 36.0.0 using at most two workers. The build reused a temporary offline dependency cache. The SDK's embedded platform-tools directory was absent and ADB was available separately on the host.
- The signed APK is `app/build/outputs/apk/debug/app-debug.apk` (2,474,838 bytes). SHA-256 `bfef967d3e493a95044432a8b789150e5207279e668538795e3b7b14ce427a7c`. APK Signature Scheme v2 and ZIP alignment verified.
- APK metadata identifies `io.github.lineagetaskbar.enabler` version 0.1.0. Xposed metadata declares `TaskbarModule` as its entry point, API 101, and static scope limited to `com.android.launcher3`. The entry point is present in DEX. The Xposed hook API is compile-only.
- The packaged manifest requests zero Android permissions, including no Internet access. It contains the settings activity, HOME intent visibility query and libxposed's local Binder provider. The runtime dependency tree contains libxposed service and interface, Kotlin standard library, and JetBrains annotations.

## Physical device tests

| ID | Check | Result |
|---|---|---|
| TC-01 | Install APK | Passed. ADB reported Success and the module settings activity launched. |
| TC-02 | Original behavior with switch off | Passed. Vector loaded the module and the launcher profile still reported no app taskbar and zero taskbar height. |
| TC-03 | Enable native taskbar | Not tested |
| TC-04 | Access taskbar in an app | Not tested |
| TC-05 | Launch an app from taskbar | Not tested |
| TC-06 | Return Home | Not tested |
| TC-07 | Open Recents | Not tested |
| TC-08 | Use gesture navigation | Not tested |
| TC-09 | Rotate device | Not tested |
| TC-10 | Lock and unlock | Not tested |
| TC-11 | Restart launcher and check preference | Not tested |
| TC-12 | Reboot and check for crash loops | Not tested |
| TC-13 | Disable taskbar and restore launcher behavior | Not tested |
| TC-14 | Compare display density | Not tested. Baseline 420. |
| TC-15 | Check unrelated app layouts | Not tested |
| TC-16 | Disable module and restore launcher behavior | Not tested |
| TC-17 | Inspect application insets | Not tested |
| TC-18 | Unsupported hooks preserve launcher behavior | Not tested |
