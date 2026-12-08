# Project progress

## Current checkpoint

- Version 0.1.4 builds with the Gradle Wrapper and produces a signed debug APK at `app/build/outputs/apk/debug/app-debug.apk` (2,481,702 bytes).
- Galaga runs Android 17, LineageOS 24.0 and Vector API 102. Version 0.1.4 was installed and verified in Trebuchet. With the navigation hint off, the native pinned taskbar rendered over an app and its Phone icon opened Dialer. The phone profile, density 420 and 1080 × 2392 display size were preserved.
- Verified hooks cover phone taskbar availability, native pinning and the LineageOS zero-height taskbar window. Details are in [ANALYSIS.md](ANALYSIS.md), with evidence by test case in [TEST_RESULTS.md](TEST_RESULTS.md).
- No REA skill, including `rea-tool-design`, was found in the installed skill locations checked on 9 December 2026. Continue with the existing JADX and SDK `dexdump` workflow unless an applicable installed skill becomes available.

## Resume

1. Reconnect Galaga over ADB and confirm 0.1.4 and `navigation_bar_hint=0`. ADB listed no device on this session's initial check.
2. Verify Home, Recents, navigation gestures, rotation and lock/unlock with the pinned bar. Compare app configuration and insets with the switch off and on.
3. Perform the once-approved reboot after the stability checks if it has not occurred. Verify the saved preference and launcher after unlock.
4. Verify that both the module switch and Vector deactivation restore native behavior. Record the final device state and keep unperformed tests marked accurately.
