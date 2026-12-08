# Project progress

## Current checkpoint

- Version 0.1.5 builds with the Gradle Wrapper and produces a signed debug APK at `app/build/outputs/apk/debug/app-debug.apk` (2,485,738 bytes). The previous session's temporary signing key was unavailable. Use `ANDROID_USER_HOME=$PWD/.local-signing` on subsequent local builds to retain the current untracked debug key.
- Galaga runs Android 17, LineageOS 24.0 and Vector API 102. Version 0.1.4 was verified in Trebuchet. Version 0.1.5 is installed and its settings app connects to Vector, which currently reports Trebuchet missing from the module scope. With the navigation hint off, the native pinned taskbar rendered over an app and its Phone icon opened Dialer. The phone profile, density 420 and 1080 × 2392 display size were preserved.
- Verified hooks cover phone taskbar availability, native pinning and the LineageOS zero-height taskbar window. Details are in [ANALYSIS.md](ANALYSIS.md), with evidence by test case in [TEST_RESULTS.md](TEST_RESULTS.md).
- No REA skill, including `rea-tool-design`, was found in the installed skill locations checked on 9 December 2026. Continue with the existing JADX and SDK `dexdump` workflow unless an applicable installed skill becomes available.

## Device validation

- Reconnected Galaga over ADB. Quickstep settled a Home swipe and entered Overview with the native pinned taskbar active and the pill hidden.
- The device owner reported that the native “Always show taskbar” switch had no effect and only two app icons were visible. The 0.1.4 hook overrode explicit unpinning. The native view reported five dock items and excluded three to fit its width limit. No Trebuchet or SystemUI crash appeared in the targeted log.

## Resume

1. Confirm Trebuchet is selected in Vector after the reinstall. Verify the 0.1.5 native pinning fix and both modes with `navigation_bar_hint=0`.
2. Verify rotation and lock/unlock with the pinned bar. Compare app configuration and insets with the switch off and on.
3. Perform the once-approved reboot after the stability checks if it has not occurred. Verify the saved preference and launcher after unlock.
4. Verify that both the module switch and Vector deactivation restore native behavior. Record the final device state and keep unperformed tests marked accurately.
