# Project progress

## Alpha v2

- `alpha_v1` is frozen at `8ff8702`. `alpha_v2` starts from that checkpoint.
- Galaga is on Android 17, LineageOS 24.0 and Vector API 102. Read-only baseline is 420 density, 1080 × 2392, gesture navigation and a hidden pill.
- After disabling Vector, the old Trebuchet PID still showed the taskbar. One approved restart produced a new PID and ROM taskbar state. The workspace cell, icon and hotseat metrics matched the pre-restart measurements.
- The 0.1.6 stability build was verified on Galaga. Home retained the stock phone profile and baseline grid metrics. The taskbar received a private profile. A short native swipe revealed the bar inside the settings app, and the navigation inset changed from 0 to 147 px. The foreground Flow app retained a 147 px bottom inset when Trebuchet had already reported 0 px. Build 0.1.7 is installed. It copies the native cached providers before reuse. In the pinned test, WindowManager gained a 147 px source on reveal and removed it after native stash. Vector scope and transient-mode UI checks remain pending. Version 0.2.0 adds the requested native hide control, auto-hide switch and transparent background. Its signed APK was 2,503,810 bytes and was verified on Galaga. Divider hide, native reveal, both auto-hide states, transparency on/off in light theme, master-switch recovery and actual WindowManager inset updates passed.
- Installed selected Token Optimizer, REA and UI/UX Pro Max skills. This session uses the project checkpoint, existing JADX output and filtered ADB evidence. The REA MCP server and CLI are unavailable here. Local builds use `ANDROID_USER_HOME=$PWD/.local-signing`.

## Resume

1. Confirm Vector scope and Flow bottom controls remain tappable. Compare the dark theme, keyboard and rotation on the device.
2. Verify Vector recovery, the master switch, and uninstallation with approved restart or reboot.
3. Preserve measured and pending cases in [TEST_RESULTS.md](TEST_RESULTS.md).

## 0.2.1 follow-up

- Added a 1–300 second timeout in the module UI, with the existing five-second default and Android accessibility timeout handling. The timeout is editable when automatic hiding is enabled.
- The native icon count now accounts for visible controls, cutouts and bubbles using the real taskbar touch target size on supported gesture phones. Galaga previously reported five dock items and excluded three.
- The reported Gallery issue concerns Gallery's own controls. On the selected screen, its taskbar navigation and tappable inset sources were zero. Aves had the same full-screen window and zero bottom navigation inset with the module on and off. The reported visual difference remains unconfirmed.
- 0.2.1 is installed and enabled on Galaga. With a saved 12-second timeout, the taskbar remained visible at seven seconds and stashed by fourteen. Three dock apps were available. The signed APK is 2,512,338 bytes.

## Public distribution preparation

- Documented the 0.2.1 installation, launcher-only scope, runtime requirements, privacy, upstream credits, and recovery. Identified the Gradle 4.6 bootstrap checked into the original project and refreshed it for the pinned 8.13 distribution.
- The local checkpoint is `checkpoint/pre-public-docs-8797fa2`. The GitHub repository was reachable but listed no branches during verification. Publication is pending.
- Captured the 0.2.1 settings on Galaga and cropped out system UI. The light-theme native/transparent comparison uses the verified 0.2.0 captures with app icons masked. See [TEST_RESULTS.md](TEST_RESULTS.md) for pending device cases.

## Alpha v3 stability checkpoint

- Alpha v2 is checkpointed at `5763b4e` with an identical tree to `2d7e64e`. Alpha v1 remains at `8ff8702`. Development is on `alpha_v3`.
- Galaga's installed launcher APK matches the existing device dump. REA and JADX are unavailable in this session. The installed SDK's DEX tools supplied the targeted disassembly.
- The first stability candidate loaded on Galaga after the approved module update and Trebuchet restart. Portrait testing confirmed reveal and hide with the gesture pill hidden. Continue with the final candidate, rotation, icon fit, split-screen, native multitasking, and recovery.
