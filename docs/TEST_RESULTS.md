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

## Alpha v3 inset investigation on Galaga

Device A001 ran Android 17 (SDK 37) at 1080 × 2392 and 420 dpi. The portrait measurements below are bottom-edge frame thicknesses from WindowManager. A zero denotes an empty source frame.

| Build and state | Navigation | Tappable | Mandatory gestures | Status bar |
| --- | ---: | ---: | ---: | --- |
| 0.3.0 enabled, Settings with transient bar visible | 264 px | 264 px | 84 px | Visible, 126 px |
| 0.3.0 enabled, Flow with taskbar stashed | 0 px | 0 px | 84 px | Visible, 126 px |
| 0.3.0 switched off, Settings and Flow in fresh Trebuchet process 6437 | 0 px | 0 px | 84 px | Visible, 126 px |
| 0.3.1 enabled, Home with Trebuchet process 6842 | 0 px | 0 px | 84 px | Hidden |
| 0.3.1 enabled, Settings with transient bar stashed | 0 px | 0 px | 84 px | Visible, 126 px |
| 0.3.1 enabled, Settings after successful short swipe to reveal | 0 px | 0 px | 84 px | Visible, 126 px |
| Revised 0.3.1 enabled, Settings with opaque pinned bar visible | 147 px | 147 px | 84 px | Visible |
| Revised 0.3.1 enabled, Settings after divider tap hid opaque pinned bar | 0 px | 0 px | 84 px | Visible |

- Flow 3.0.5 (20) crashed at 22:56:30.585 IST on 0.3.0 after the taskbar was revealed and Flow returned to the foreground. ADB recorded the reported exception. The device owner repeated the portrait switch with the module off in a fresh process and reported that Flow worked.
- Switching off the module left the original PID 2521 active until the approved restart. PID 6437 reported `isTaskbarPresent:false` and `isTaskbarPresentInApps:false`. Process-local hook lifetime explains the difference between toggling the preference and starting a fresh process.
- On 0.3.1, a short portrait swipe in Android Settings changed `mIsStashed` from true to false. The launcher cell (159 × 221 px), icon (147 px) and hotseat (242 px) matched the recorded stock metrics. The independent taskbar profile uses a 201 px bar height.
- A controlled Settings test armed the 12,000 ms timeout at uptime 1,143,080 ms. The hide animation began 12,010 ms later and the stashed navigation and tappable sources stayed at 0 px.
- The device owner repeated the portrait reveal-and-switch sequence on 0.3.1 and confirmed Flow worked. The ADB crash buffer contained no new Flow padding exception during the retest.
- In Flow's fullscreen video at rotation 90°, WindowManager reported a 2392 × 1080 app window, navigation and tappable sources at 0 px, and an 84 px bottom gesture source. The first tested upward swipe changed Quickstep's gesture availability from false to true and `mIsStashed` from true to false. Pressing Back restored portrait. Opening the notification shade then produced the correct 1080 × 2392 display frame and a 126 px status-bar source. The screenshot showed an aligned clock, date, and status icons.
- In portrait split screen with transparency on, Settings occupied `[0,0][1080,1183]` and Flow occupied `[0,1209][1080,2392]`. A short swipe revealed the bar. The taskbar navigation and tappable source frames remained empty, and its mandatory gesture source remained 84 px. No new Flow crash followed the test.
- The first 0.3.1 build opened Messaging in the native Bubbles task over Settings. ADB confirmed that the bubble and its app window were visible and the taskbar navigation and tappable sources were empty. This tests native app-bubble floating windows. Freeform desktop windows remain untested.
- With native Always show taskbar on and transparency enabled, Trebuchet reported a 147 px pinned bar and `mIsStashed=false`. Trebuchet and WindowManager both reported 0 px navigation, 0 px tappable and 84 px mandatory bottom gesture insets. A separate transient capture showed five dock slots and the two native controls fitting within the 1080 px screen.
- In the first 0.3.1 build with transparency off and native pinning on, the navigation, tappable and mandatory bottom gesture sources were 147 px when the bar was visible. All three dropped to 0 px after tapping the divider. The zero mandatory gesture inset is different from the stock gesture geometry, so the revision retains the stock gesture source in opaque pinned mode too.
- The first 0.3.1 build completed `assembleDebug` and `lintDebug` with zero lint errors and 50 warnings. `testDebugUnitTest` found no sources. Its signature matches the installed 0.3.0 signer. Its APK SHA-256 is `801f2171d4badc29a7bc7ed71309473dec2eef2701acbf668b370a6607ce6f7d`.
- The revised 0.3.1 build passed the same build and lint checks with 50 warnings, verified against the same signer, and passed ZIP alignment. APK SHA-256 `ecc1e7390643f126eb8911d661a77dd4c1f4f59426aca7ab65e813afbcd29187`.
- After the approved reboot, `sys.boot_completed=1` and Trebuchet PID 4369 loaded the matching installed APK. Both pinned and transient modes could be revealed. With the transient bar revealed, Flow returned to the foreground without a new padding exception and its bottom navigation, tappable, and mandatory gesture source thicknesses were 0, 0, and 84 px. The native mode was returned to transient using the divider menu before uninstall.
- The approved uninstall removed the module APK. Fresh process 6528 reported no taskbar in apps, a visible Home status bar, and the stock 0 px navigation, 0 px tappable and 84 px bottom gesture frames. The launcher cell (159 × 221 px), icon (147 px) and hotseat (242 px) dimensions matched the baseline. The verified 0.3.1 APK then reinstalled successfully.
- Remaining coverage includes reverse landscape, freeform desktop windows, and the exact numeric padding argument that Flow rejected.

## December 15, 2026 · 0.3.2 landscape candidate

- `assembleDebug` and `lintDebug` passed with 0 errors and 65 warnings. `testDebugUnitTest` had no sources. APK alignment and the signer match against installed 0.3.1 passed. SHA-256 `a7ce7f27f0616f0f84567c30d2a77993af13bf0bdecccd324a1702c213fe6928`.
- On 0.3.1 in fullscreen Flow at 90°, a single 128 px upward swipe from the center of the bottom edge left the bar stashed. Two immediate swipes got past the immersive navigation gate. Slower separate swipes repeatedly returned to the gate.
- After updating to 0.3.2 and restarting Trebuchet (PID 6073), the same single swipe changed `mIsStashed` from true to false with Flow remaining in front. Trebuchet reported a 2392 × 1080 px taskbar profile, a full-width 327 px window, a 201 px taskbar height, five hotseat icons, and zero exclusions. The native touch bounds changed from empty to `Rect(0, 63 - 2392, 327)` in taskbar window coordinates. Navigation and tappable app inset sources remained 0 px, the mandatory bottom gesture source was 84 px, and the edge gesture sources were 78 px on each side.
- The final visual and input checks on 0.3.2 failed. WindowManager marked the window ready, but on 270° the screenshot showed only the status bar and InputDispatcher reported the taskbar surface at alpha 0 with `NOT_VISIBLE` after 1.25 seconds. The taskbar navigation leash had a zero insets hint and the reported source frame was empty. The follow-up must pass both a screenshot check and an actual icon tap.
- 0.3.3 assembled, passed lint with 0 errors and 65 warnings, and passed ZIP alignment and signer matching. The unit test task had no sources. APK SHA-256 `1616d4a972c8b4a79c86dd5a98b7f1bad94ef678fef6535ab337003192530ea9`.

### Landscape branch checkpoints

- 0.3.3 in Settings at 90° revealed on 65 px and 90 px swipes, retaining window alpha 1. A 128 px swipe went to Home after starting an in-app reveal. InputDispatcher briefly reported alpha 0 and empty touch bounds during the transition. On 0.3.4, the 65 px swipe showed the taskbar over Settings at alpha 1 and stashed after five seconds. The 128 px swipe reached Home with no in-app reveal timeout armed.
- In immersive Flow at 90°, 0.3.3 exposed a visible taskbar on the first swipe. The navigation provider was 1 px, its fake app control had a zero inset hint, and the tappable provider was empty. The held touch stayed active through five seconds and release rearmed the native timeout. 0.3.4 showed the transparent row and opened Trebuchet's All Apps panel when its icon was tapped. A separate tap at `(1196, 830)` near the top of the taskbar still caused an early stash.

### 0.3.6 validation on Galaga

- `assembleDebug` and `lintDebug` passed with 0 errors and 66 warnings. The unit-test task had no sources. ZIP alignment and signer matching against 0.3.3 passed. APK SHA-256 `f263d133e92562f1df427f25ab10dc2f7a988456c9540685badda2e70ffd2857`.
- In immersive Flow at 90° and 270°, the first 128 px swipe revealed a touchable taskbar at alpha 1. After auto-hide, Flow retained focus, navigation returned to hidden, the transient bar type cleared and the taskbar touch region emptied. An actual All Apps tap at 90° opened Trebuchet's overlay.
- At 90°, holding the same taskbar background point for 5.5 seconds kept it visible. It remained visible three seconds after release. The native alarm was rearmed on release and the hide animation began 5,019 ms later.
- Settings had a visible and touchable bar after a short landscape swipe at 270° and a short portrait swipe after rotation. WindowManager reported a 1 px landscape leash and 0 px overrides for base, normal and starting application windows. The portrait navigation and tappable sources were 0 px and the mandatory bottom gesture inset was 84 px. Trebuchet stayed on PID 7218 through the rotation sequence. The 0.3.5 relayout exception did not recur during 0.3.6 testing.
- Settings and the module settings app opened together through native Overview. A follow-up using Android's native split stage confirmed reveal from stashed at 0° and 90°, with both panes visible and the taskbar touchable at alpha 1. WindowManager reported an empty app reservation and an 84 px mandatory bottom gesture region. No crash was recorded in the tested launcher process.
- Turning off the master switch and restarting Trebuchet restored the stock phone profile in PID 8275, with taskbar in apps disabled and 0 px navigation, 0 px tappable and 84 px mandatory bottom gesture insets. Restoring the switch loaded the verified module in PID 8385. Temporary rotation settings were restored and the Flow task was reopened.

### 0.3.7 Home status bar regression

- Baseline 0.3.6 reproduced the report in portrait. Trebuchet owned the focused Home window and WindowManager reported a 126 px status-bar source with `visible=false`.
- `assembleDebug` and `lintDebug` passed with 0 errors and 62 warnings. The unit-test task had no sources. ZIP alignment and the existing debug signer verified. APK SHA-256 `12fb8d445b87b2a98c81759ffcf05466c65e79b8f57c31b1cd668f12ddf64174`.
- Enabled 0.3.7 restored a visible 126 px status-bar source on Home in portrait and in a forced landscape display rotation. Opening Settings kept the status bar visible. A short landscape swipe revealed the bar at alpha 1 and Settings retained focus. A longer swipe returned to Home with the status bar visible. Rotation with the bar visible and then stashed preserved native status and navigation behavior. Auto-hide stashed after the configured five seconds and stayed off beyond six seconds when disabled.
- Settings and the module settings app stayed visible in portrait split screen during a transparent taskbar reveal. Tapping Phone opened a native Bubbles task.
- Disabling the master switch and starting a fresh launcher restored the stock phone profile, visible Home status bar, and navigation, tappable and mandatory bottom gesture insets of 0, 0 and 84 px. Re-enabling loaded the module in a fresh process. A data-preserving uninstall removed the APK from `pm path`, but Vector still loaded the module after restarting Trebuchet. The signed APK was reinstalled and loaded again.
- A full uninstall followed by a fresh Trebuchet process restored the same stock profile and bar insets. Reinstallation required activating the module and applying its declared Trebuchet scope in Vector. The five-second auto-hide, transparency and bubble preferences were restored. PID 16163 loaded the isolated hooks and Home still showed its 126 px status-bar source.
- In Flow at 90°, both system bars were hidden before reveal. The first 128 px swipe showed the taskbar at alpha 1 with a nonempty touch region. It stayed visible through a 5.5-second background press and three seconds after release. Once the timeout elapsed, both system bars returned to hidden and the taskbar touch region emptied. A direct Home action showed the 126 px landscape status bar. Resuming Flow restored immersive visibility, and leaving fullscreen with Back restored the portrait status bar in Flow and on Home. Reverse-landscape immersive reveal was device-tested on 0.3.6. Review of the 0.3.7 diff confirmed that the landscape gesture and taskbar inset hooks were retained.
