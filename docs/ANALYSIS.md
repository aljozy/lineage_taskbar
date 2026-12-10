# LineageOS Taskbar Enabler analysis

## Device and ROM

Read-only ADB inspection on 8 December 2026 identified one authorized device. The launcher was in gesture navigation mode (`NO_BUTTON`, secure navigation mode `2`). LineageOS reported `navigation_bar_hint=0`, so the gesture pill was hidden throughout the in-app tests. The baseline display was 1080 × 2392 at physical density 420, with no size or density override reported.

| Field | Observed |
|---|---|
| Device codename and ABI | `Galaga`, `arm64-v8a` |
| Android | 17, SDK 37 |
| LineageOS | `24.0-20261019-UNOFFICIAL-Galaga` |
| Security patch | `2026-10-01` |
| Default HOME | `com.android.launcher3/.uioverrides.QuickstepLauncher` |
| Launcher | `com.android.launcher3`, process `com.android.launcher3`, version 17 (37), Quickstep service `com.android.quickstep.TouchInteractionService` |
| Launcher APK | `/system_ext/priv-app/Launcher3QuickStep/Launcher3QuickStep.apk`. ADB reported one APK and no splits. |
| SystemUI | `com.android.systemui`, version 17 (37), `/system_ext/priv-app/SystemUI/SystemUI.apk` |
| Xposed and root | `vectord` and process name `org.matrix.vector.manager` observed. The manager had no standalone package metadata visible to ADB. The settings service successfully reported Vector API 102. Its product build version was not captured. KernelSU manager v3.3.1 (32680) was visible. |

ADB reported a launcher-owned `Taskbar` window. The Quickstep service reported `isPhone:true`, `isTaskbarPresent:false`, `isTaskbarPresentInApps:false`, and taskbar height `0.0px`. These observations establish that Trebuchet already owns the native taskbar window on this ROM and the profile disables the app taskbar. No explicit LineageOS `enable_taskbar` override was returned. The installed launcher's `SettingsModule` enables that URI by default. The module leaves the native setting under LineageOS control.

The pulled launcher APK is in an ignored local device dump named `Launcher3QuickStep.apk` (21,753,576 bytes, SHA-256 `85267f4a196c84923aba540a7d7f4b3575bdd58aa3b69df56317ec41b050e457`). JADX 1.5.7 examined its two DEX files with one worker and resources disabled. JADX reported errors in the full run, so the selected factory, configuration fields and sizing calls were checked against SDK `dexdump` output as well. No SystemUI APK was needed for this mapping. [JADX release](https://github.com/skylot/jadx/releases/tag/v1.5.7)

## References and toolchain

Sources are read-only checkouts under the workspace's `references/`. Frameworks Base is sparse at `packages/SystemUI`.

| Checkout | Branch | Commit |
|---|---|---|
| `pixel-taskbar-enabler` | `main` | `061b93b0d6c208ef4ee5357e3333ee6a8ffdb71c` |
| `android_packages_apps_Trebuchet` | `lineage-22.2` | `893f247c0e6768ec09288eb95c7b700af1cbf98b` |
| `android_frameworks_base` | `lineage-24.0` | `2944bd692daa13ad76fdf9a1914f15d62b2f846f` |
| `libxposed-api` | `master` | `79b75b49255a257d38f67bce2e928649dc2fc6c9` |

CachyOS on an AMD Ryzen 5 5500U reported 5.6 GiB usable RAM, 2.2 GiB available at inspection, 5.6 GiB swap, and 66 GiB workspace disk space. ADB 37.0.3 and Git 2.56.1 were on PATH. The host already had Corretto JDK 21.0.13.1, Gradle 8.13, AGP 8.13.2 artifacts, Android platform 36, and Build Tools 36.0.0. IntelliJ also bundles JBR 25.0.4. SDK 37, Gradle 9.3.1, and Apktool were not located. The standalone build targets SDK 36 so it can reuse the local toolchain. Runtime hooks are restricted to SDK 37. The user approved the temporary JADX download.

## Pixel upstream and Trebuchet mapping

Pixel Taskbar Enabler is GPLv3 and uses Java hooks, a Views UI, and a Gradle Kotlin DSL project with app and annotation-processing modules. Its wrapper pins Gradle 9.3.1 and AGP 9.1.0 with SDK 37. Its modern entry point is `XPLauncher` with API 101 metadata, libxposed API 101.0.1, service 101.0.0, and static Pixel Launcher and SystemUI scope. It also declares legacy Xposed metadata and compile-only API 82. Upstream waits on provider-backed preferences, uses `taskBarMode=1` to enable, and can restart both Pixel Launcher and SystemUI through a root shell. [Pixel Taskbar Enabler](https://github.com/beymans-code/pixel-taskbar-enabler)

The standalone project adapts its Java module entry, native taskbar approach, Views settings, and modern API 101 metadata. The module uses framework-provided local remote preferences for the boolean switch and Xposed logs for hook diagnostics. Upstream tablet and large-screen changes affect more than taskbar availability. Its root restart, recents, styling, bubbles and network/update features are outside scope. The local [JingMatrix libxposed-api checkout](https://github.com/JingMatrix/libxposed-api) documents API 102. The module consumes the published [libxposed API](https://github.com/libxposed/api) and [Service](https://github.com/libxposed/service) artifacts for API 101. [Vector release notes](https://github.com/JingMatrix/Vector/releases)

| Upstream class/method | Trebuchet equivalent | Verification evidence | Required modification |
|---|---|---|---|
| Pixel-targeted `com.android.launcher3.Flags.enableTaskbarOnPhones()` | Installed taskbar availability is computed in `DeviceProperties$Factory.createDeviceProperties(LauncherDisplayInfo, WindowBounds, DeviceConfiguration, boolean): DeviceProperties` | Installed DEX calls the factory with the builder's `WindowManagerProxy.isTaskbarDrawnInProcess()` result. The factory sets availability for `isLargeScreen && drawInProcess`. The older checkout instead references `com.android.wm.shell.Flags.enableTinyTaskbar()` in `DeviceProfile`. | Hook the verified factory and update only its returned profile's taskbar flag on eligible phone requests. |
| `LauncherDisplayInfo.isTablet()` | `LauncherDisplayInfo.isLargeScreen(WindowBounds): boolean` on device. The older checkout uses `DisplayController.Info.isTablet(WindowBounds): boolean` and a 600 dp threshold. | Installed factory stores both `isLargeScreen` and `isPhone` as native profile values. | Preserve the native classification. |
| `TaskbarConfiguration` and `DeviceProperties` constructor hooks | `com.android.launcher3.deviceprofile.TaskbarConfiguration(boolean)`, `isTaskbarPresent(): boolean`, and the factory's returned `DeviceProperties` | Installed DEX confirms the boolean instance field and getter. The factory constructs the value before `DeviceProfile` uses it for `TaskbarProfile.Factory.createTaskbarProfile` and size calculation. A separate default `DeviceProfile()` also creates a disabled configuration. | Update the factory's taskbar configuration before it reaches profile construction. Preserve the fallback constructor. |
| Pixel taskbar lifecycle and state hooks | Installed `TaskbarManagerImpl.recreateTaskbarForDisplay(PerDisplayTaskbarResource, int, String): void` and `TaskbarActivityContext.init(TaskbarSharedState, boolean, int): void` | The installed manager uses the same profile availability and preserves the SystemUI navigation-bar-disabled state check. The older checkout has `TaskbarManager.recreateTaskbar(): void` and `TaskbarActivityContext.init(TaskbarSharedState): void`. | Use native lifecycle and settings gates. |
| Pixel view and stash hooks | Installed `TaskbarViewController`, `TaskbarStashController`, `TaskbarInsetsController`, `TaskbarLauncherStateController` and `com.android.quickstep.InputConsumerUtils` | Installed input selection checks taskbar availability, phone mode and stashed launcher state before creating `TaskbarUnstashInputConsumer`. The insets controller still manages the native window's inset providers. | Keep the native controllers. `TaskbarModeUtil.isPinned(LauncherDisplayInfo): boolean` and `TaskbarFeatureEvaluator.isPinned(): boolean` both read `LauncherPrefs.get(ConstantItem): Object` for `TASKBAR_PINNING`. Override that exact read after making taskbar available for a phone profile so both sizing and the taskbar window select the native pinned variant. |
| Pixel `SystemUiActivator` | Native `SystemUiProxy.notifyTaskbarStatus(boolean, boolean): void` | The installed launcher already owns the taskbar window and communicates with SystemUI. Pixel's separate SystemUI code targets bubbles and overflow. | Scope to the installed launcher package and main process only. |

## Implemented strategy and limits

The module validates the factory signature and all referenced fields before installing three launcher-process interceptors. It reads the disabled-by-default framework preference at launcher initialization. When enabled, the interceptor updates the fresh `TaskbarConfiguration` only for a phone profile requested with gesture navigation, launcher-side drawing, and no external or multi-display layout. A second interceptor on `LauncherPrefs.get(ConstantItem): Object` changes only the `TASKBAR_PINNING` read, after the hook has enabled an eligible phone profile. It leaves stored launcher pinning preferences and LineageOS navigation settings untouched. The installed system launcher is precompiled in ART's `speed` mode. The module deoptimizes the two verified native mode selectors, their pinning checks, and the two constructors that consume those results so precompiled call sites reach the hook. A third interceptor handles `TaskbarActivityContext.getDefaultTaskbarWindowSize(): int`, which returns zero when LineageOS hides the navigation hint. For an enabled pinned taskbar, it replaces that zero with the native persistent profile height and corner radius. The intervening `TaskbarActivityContext.init(TaskbarSharedState, boolean, int)` call is deoptimized for the same precompiled-launcher reason. The rest of the original profile and window layout remain native. The app requests a launcher restart after changing the preference so cached profiles are rebuilt.

The installed `TaskbarModeUtil` chooses transient mode for unpinned gesture navigation and allows native pinning. On 0.1.0, Vector loaded the module and the factory hook raised the taskbar height to 201 px while preserving `isPhone:true`. The native input consumer was selected in Android Settings, but the swipe left the taskbar stashed. The installed DEX shows that the stash gate calls `TaskbarUiState.isTransientTaskbar()`, whose original phone exclusion conflicts with `TaskbarActivityContext.isTransientTaskbar()` for the enabled profile. The 0.1.1 interceptor tested that check. With the gesture pill hidden, ADB and the device owner still observed a home-only taskbar. The 0.1.2 pinning hook alone still left the precompiled launcher in transient mode. In 0.1.3, Vector logged `Selected native pinned taskbar mode` after deoptimizing the verified call sites. In Android Settings the launcher reported `isTaskbarPresentInApps:true`, a 147 px (56 dp) taskbar profile and a 147 px bottom inset. The device owner saw the bar only with the pill enabled. JADX confirmed that `getDefaultTaskbarWindowSize()` returns zero for gesture navigation when the navigation hint is hidden, independently of the profile and insets. The 0.1.4 window-size hook addresses this last branch while leaving the hint and handle controllers intact. See the [device test matrix](TEST_RESULTS.md).

On 0.1.4, with the pill hidden, the launcher logged `Sized native taskbar window with the gesture pill hidden.` ADB measured the taskbar window at `[0,2203][1080,2392]` while the settings app was foregrounded. The earlier 0.1.3 frame was `[0,2392][1080,2392]`. A cropped visual check showed the pinned icons and no gesture pill. Tapping the Phone icon opened Dialer.

Trebuchet's own `TaskbarView.getIgnoreCountForTaskbarIcons(int, int)` reserves room for native controls and drops icons above its computed width limit. The device reported five hotseat items, zero predictions, three excluded icons, and recent apps disabled. The module leaves the native icon policy in effect.

The 0.1.4 pinning hook also masked a stored unpinned choice. In 0.1.5 it supplies a default value only when the exact `TASKBAR_PINNING` key is absent. The native toggle still writes the launcher preference. A zero-height window fallback uses the selected native mode's profile, and the verified stash gate now recognizes an enabled transient phone taskbar. Device verification of the revised toggle is pending.

## Alpha v2 investigation

Galaga still had the Alpha v1 taskbar in process 10129 after Vector was disabled. After the approved restart, Trebuchet used process 14464 and reported `isTaskbarPresent:false`. The portrait workspace reported a 159 × 221 px cell, a 147 px icon, and a 242 px hotseat bar both before and after the restart. Density was 420 and the display remained 1080 × 2392 with the gesture pill hidden. Those observations support in-memory persistence on this device. Alpha v1 has no writer for the launcher database or the native pinning value. Trebuchet's own pinning menu writes its preference, and recovery leaves it intact.

Alpha v1 enables taskbar availability while Trebuchet builds shared profiles. The installed `DeviceProfile.getHotseatLayoutPadding(Context)` branches on that same flag. Alpha v2 intercepts `TaskbarManagerImpl.recreateTaskbarForDisplay(PerDisplayTaskbarResource, int, String)` and gives that call a private `DeviceProfile.copy()`. Availability is changed only while that profile and `TaskbarActivityContext.applyDeviceProfile(DeviceProfile)` build taskbar-owned objects. The launcher's invariant profile cache remains stock.

The installed transient path reports the stashed height from `TaskbarStashController.getContentHeightToReportToApps()` even while the bar is visible. With the gesture pill hidden that value can be zero. Alpha v2 uses the visible transient bar's native touchable height for the app navigation and tappable-element insets and preserves the native stashed and IME behavior. `TaskbarInsetsController.setProviderInsets(InsetsFrameProvider, int, int)` remains responsible for publishing the insets. Alpha v1's pinned bar already reported 147 px, so the reported Vector overlap still requires a physical retest, including whether Vector's window consumes the native inset.

### Hidden taskbar inset in WindowManager

The user reproduced the gap in Flow with the taskbar hidden. The same snapshot had `mIsStashed=true`, a zero stashed height, and zero navigation and tappable-element insets in Trebuchet. WindowManager still showed both sources at `[0,2245][1080,2392]`, preserving the old 147 px reservation.

The installed `TaskbarInsetsController.getProvidedInsets(InsetsFrameProvider[], int)` returns and mutates the cached provider instances. `TaskbarActivityContext.notifyUpdateLayoutParams()` only submits when its last layout's `copyFrom` detects a change. With mutable providers shared by the cached and current layouts, a provider can change in both objects before comparison. The 0.1.7 candidate copies those provider objects before the taskbar changes them so the native comparison can see the old and new sizes. It retains the native provider identifiers and leaves application layouts and IME policy alone.

Alpha v2 uses the divider's verified `setUpCallbacks(TaskbarViewCallbacks)` path to attach a short tap to the pinned or transient native stash method. The native long press and bottom-edge input consumer remain in place. The auto-hide switch controls `TaskbarStashController.onTaskbarTimeout(Alarm)` only for module-owned taskbars. Transparency scopes zero alpha to the native background paints during `TaskbarBackgroundRenderer.draw(Canvas)`; it restores both paint values at the end of the draw.


### Timeout and icon capacity

The installed `TaskbarStashController.getTaskbarAutoHideTimeout(): long` requests Android's accessible recommendation for a 5,000 ms delay. 0.2.1 hooks that delay only for taskbar-owned contexts when the user chooses a non-default value. The native timeout scheduler and stashing logic remain in place.

`TaskbarView.calculateMaxNumIcons(): int` reserves inline navigation-button spacing at both edges before counting native icon cells. Galaga uses gesture navigation and reported five hotseat items with three excluded. The 0.2.1 calculation permits more of those items when they physically fit, reserves two complete cells for native controls, and retains cutout, bubble and edge clearance. It preserves native cell dimensions and falls back to Trebuchet's count for a bottom cutout or start-aligned layout.

Nothing Gallery was foregrounded on the affected screen with a zero bottom navigation, mandatory gesture and tappable inset. That snapshot showed no stale taskbar reservation. It cannot determine how Gallery sizes its own toolbar, so no application-specific layout change was added.

## Alpha v3

In Galaga's verified Trebuchet APK, `TaskbarStashController$1.onAnimationStart(Animator)` updates the stash state, refreshes the native inset providers through `onIsStashedChanged`, and cancels the existing `Alarm`. The pinned content-height path can still return the stashed height during the animation. The native animation-end callback clears the animator and does not republish the insets. Alpha v3 asks Trebuchet to publish them after that callback completes. The actual cause of any remaining navigation control offset must be checked separately from the app inset source.

The same listener formerly armed auto-hide at the end of reveal. Alpha v3 arms Trebuchet's own uptime-based alarm at reveal start and skips redundant arming at reveal end when the alarm is already pending. Native interaction callbacks can still reset it. The scheduler reads the current duration and accessibility recommendation, and ignores Home and pending stash transitions. A divider tap cancels the native alarm before hiding.
