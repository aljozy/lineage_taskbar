# Device test results

Target device and baseline are documented in [ANALYSIS.md](ANALYSIS.md).

## Debug build verification

- Gradle Wrapper 8.13 completed `:app:assembleDebug` with JDK 21, AGP 8.13.2, SDK 36 and Build Tools 36.0.0 using at most two workers. The build reused a temporary offline dependency cache. The SDK's embedded platform-tools directory was absent and ADB was available separately on the host.
- The signed APK is `app/build/outputs/apk/debug/app-debug.apk` (2,485,738 bytes). SHA-256 `54a5b019bc9c193b7854ecfb9f0e8e196799a0bf3965ccf01cc52101a8ed0d5a`. APK Signature Scheme v2 and ZIP alignment verified.
- APK metadata identifies `io.github.lineagetaskbar.enabler` version 0.1.5. Xposed metadata declares `TaskbarModule` as its entry point, API 101, and static scope limited to `com.android.launcher3`. The entry point is present in DEX. The Xposed hook API is compile-only.
- The packaged manifest requests zero Android permissions, including no Internet access. It contains the settings activity, HOME intent visibility query and libxposed's local Binder provider. The runtime dependency tree contains libxposed service and interface, Kotlin standard library, and JetBrains annotations.

## Physical device tests

On 0.1.0, Trebuchet logged `Launcher signature verified. Enable Taskbar is off.` after activation. Vector delivered the settings Binder after restarting the settings app, which reported API 102. With the switch on and Trebuchet restarted, the launcher logged `Enabled native taskbar availability on a phone profile.` In Android Settings, Quickstep selected `TaskbarUnstashInputConsumer` but the swipe finished with `FLAG_STASHED_IN_APP_AUTO` and the taskbar hidden. A follow-up 0.1.1 build changed the transient state check. Both ADB and the device owner still observed a home-only taskbar with the gesture pill hidden. The 0.1.2 pinning hook did not change the variant in the launcher precompiled in ART's `speed` mode. After deoptimizing the verified call sites, 0.1.3 logged `Selected native pinned taskbar mode.` Trebuchet reported `isTaskbarPresentInApps:true` with Android Settings foregrounded and a native bottom navigation inset of 147 px. With the pill hidden (`navigation_bar_hint=0`), this measured profile and inset state. The device owner confirmed the actual taskbar still required the pill. The installed launcher returns a zero-height default taskbar window when the pill is hidden. Build 0.1.4 handles that window-size branch.

| ID | Check | Result |
|---|---|---|
| TC-01 | Install APK | Passed on 0.1.4 and 0.1.5. ADB installed both builds and both settings activities opened. Vector connects on 0.1.5, but returned a scope without Trebuchet after the reinstall. |
| TC-02 | Original behavior with switch off | Passed. Vector loaded the module and the launcher profile still reported no app taskbar and zero taskbar height. |
| TC-03 | Enable native taskbar | Passed on 0.1.4. Native pinned taskbar reported `isTaskbarPresent:true` (147 px). |
| TC-04 | Access taskbar in an app | Passed on 0.1.4. A foreground app had a visible 189 px taskbar window with `navigation_bar_hint=0`. On 0.1.3 the same hidden-pill window was 0 px. |
| TC-05 | Launch an app from taskbar | Passed on 0.1.4. Tapping the Phone taskbar icon opened the system Dialer. No call was placed. |
| TC-06 | Return Home | Passed on 0.1.4. Quickstep logged `onSettledOnEndTarget HOME` after a bottom-edge swipe from the module app. |
| TC-07 | Open Recents | Passed on 0.1.4. The app-switch input produced Trebuchet's `FLAG_IN_OVERVIEW` state. |
| TC-08 | Use gesture navigation | Home gesture passed on 0.1.4 with the pill off. Recents was tested separately with the app-switch input. |
| TC-09 | Rotate device | Not tested |
| TC-10 | Lock and unlock | Not tested |
| TC-11 | Restart launcher and check preference | Passed on 0.1.4. The enabled preference persisted and the hook loaded in the restarted Trebuchet process. |
| TC-12 | Reboot and check for crash loops | Not tested |
| TC-13 | Disable taskbar and restore launcher behavior | Not tested |
| TC-14 | Compare display density | Passed. Physical density 420 and size 1080 × 2392 before activation and with 0.1.4 enabled. |
| TC-15 | Check unrelated app layouts | Not tested |
| TC-16 | Disable module and restore launcher behavior | Not tested |
| TC-17 | Inspect application insets | 0.1.4 provided a 147 px bottom navigation inset. The settings screen and native taskbar were visually distinct in the bottom-screen capture. Broader app layout coverage is pending. |
| TC-18 | Unsupported hooks preserve launcher behavior | Not tested on a physical unsupported build. A host check verified that a missing class, mismatched return type, secondary process, and unsupported SDK register no hooks. |
| TC-19 | Change native Always show taskbar mode | Failed on 0.1.4 because the module forced the pinning preference. Retest on 0.1.5 pending explicit scope selection in Vector. |

## Alpha v2 regression matrix

Signed 0.2.0 debug APK built successfully with the Gradle Wrapper. ZIP alignment, launcher-only API 101 Xposed metadata, and zero manifest permissions verified. SHA-256 `121c5153659baff6737eef70bd943a7ef9a6d804f8aa1aeb29eb5a5f715e4756`.

Galaga baseline after the approved Vector disable and Trebuchet restart. Density 420, size 1080 × 2392, gesture navigation, hidden pill, 159 × 221 px workspace cells, 147 px workspace icons and 242 px hotseat bar. The old launcher process retained the Alpha v1 taskbar until restart. The new process reported the ROM phone state with no app taskbar.

| ID | Scenario | Result |
|---|---|---|
| TC-01 | Enable taskbar | Passed on 0.2.0. Trebuchet logged a private phone taskbar profile and displayed the native bar. |
| TC-02 | Disable master switch | Passed on 0.2.0. After restart, both taskbar profiles returned to the stock disabled state. Re-enabling affected only the taskbar profile. |
| TC-03 | Manually hide | Passed on 0.2.0. Divider tap stashed the bar and removed the WindowManager bottom navigation inset. |
| TC-04 | Reveal | Passed on 0.2.0. The short bottom-edge swipe opened the bar again with the gesture pill hidden. |
| TC-05 | Auto-hide off | Passed on 0.2.0. The revealed bar remained unstashed for seven seconds, beyond the normal five-second timeout. |
| TC-06 | Auto-hide on | Passed on 0.2.0. The native timeout hid the bar within the six-second observation. |
| TC-07 | Compare homescreen spacing | 0.1.6 and 0.2.0 kept the Home profile stock and matched the measured baseline metrics. Full visual comparison is pending. |
| TC-08 | Disable in Vector and restart | Alpha v1 recovery passed. Alpha v2 retest pending. |
| TC-09 | Uninstall and restart | Passed on 0.2.0. Both profiles returned to the ROM state and the 159 px cell width and 242 px hotseat bar matched baseline. |
| TC-10 | Reboot after uninstall | Not tested |
| TC-11 | Vector scope controls | Not tested |
| TC-12 | App bottom navigation | Not tested |
| TC-13 | Hide/reveal insets | Failed on 0.1.6 in Flow. Trebuchet reported 0 px stashed while WindowManager retained a 147 px frame. Passed a pinned-mode ADB retest on 0.1.7. WindowManager added a 147 px navigation and tappable frame on reveal and withdrew both after stash. Transient mode and Vector visual/tap checks remain pending. |
| TC-14 | Keyboard | Not tested |
| TC-15 | Transparent background on | Passed on 0.2.0 in light theme. Foreground matched in both captures. The flat sampled background was RGB 250/250/250 with transparency on and icons stayed visible. The navigation inset stayed 147 px. |
| TC-16 | Transparent background off | Passed on 0.2.0. The equivalent sample returned to RGB 251/249/248 with the native background and the same 147 px inset. |
| TC-17 | Light and dark readability | Light-theme icons visible in both modes. Dark-theme comparison pending. |
| TC-18 | Rotate | Not tested |
| TC-19 | Home and Recents gestures | Not tested |
| TC-20 | Reinstall | Same-signature update to 0.2.0 passed with master preference and scope retained. Fresh reinstall remains pending. |
| TC-21 | Density and smallest width | Passed on 0.1.6. Smallest width 411 dp and density 420 matched the stock baseline. |
| TC-22 | Alpha v1 functionality | Not tested |

## 0.2.1 follow-up

The signed 0.2.1 debug APK installed and loaded in Vector on Galaga. Trebuchet reported five dock entries and two exclusions, up from two rendered app icons to three. The APK requests zero permissions and retains launcher-only Xposed API 101 metadata.

Nothing Gallery and Aves were observed with full 1080 × 2392 app windows and no taskbar bottom reservation on the affected screens. The reported app-toolbar shift remains unconfirmed as a module regression. No app-specific layout patch was applied.

The saved 12-second timeout was tested after a Trebuchet restart. The bar was open at seven seconds and stashed at fourteen. This brackets the configured delay with the gesture pill hidden. Aves was then compared in the same activity after restarting Trebuchet with the master setting on and off. Both runs had a 1080 × 2392 app frame and a zero bottom navigation source. The module was re-enabled after the comparison.

0.2.1 APK SHA-256 `2db0b0d466021fcf0c604aeed702e0731c2c1c5aed76090c7ff681544238fb99`.

## Public distribution checks

- Offline Gradle 8.13 with JDK 21, SDK 36 and Build Tools 36.0.0 completed `assembleDebug`, `testDebugUnitTest` and `lintDebug`. The unit-test task found no test sources. Lint reported zero errors and 35 warnings, including 32 private-API findings in reflective launcher integration.
- Verified the signed 0.2.1 debug APK with APK Signature Scheme v2 and checked ZIP alignment. Its manifest requests zero permissions. Packaged Xposed metadata pins API 101 and scopes the module to `com.android.launcher3`. Its SHA-256 matches the 0.2.1 build above.
- Confirmed the connected Galaga reports `arm64-v8a` and shows the 0.2.1 settings with Vector API 102. The live screenshot run captured the configuration controls. The taskbar comparison shows prior 0.2.0 verification captures. No new reboot, restart, scope, or app-layout test was performed.
- Repeated the offline checks through the regenerated Gradle 8.13 wrapper. Its bootstrap JAR matched Gradle's published checksum. The distribution SHA-256 is pinned in the wrapper properties.
