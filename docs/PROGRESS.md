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

## December 14 inset investigation

- `checkpoint/alpha-v3-pre-inset-2026-12-14` captures HEAD `79d58c2` and all five pre-existing working-tree edits. The installed 0.3.0 APK was preserved in temporary storage for device rollback.
- Reproduced the Flow 3.0.5 padding exception on the enabled build. A fresh process with the master switch off restored the stock phone profile and Flow background/resume worked for the device owner.
- The 0.3.1 candidate restores native transient inset sizing, keeps the existing provider snapshot protection, treats the transparent pinned bar as an overlay, and requests hidden status bars on the Home window. The revision also retains the stock mandatory gesture source in both pinned modes.
- Flow, fullscreen landscape reveal and return, the notification shade, opaque and transparent pinning, split screen, native bubbles, and the configured timeout were exercised on Galaga. See the build and per-state measurements in [TEST_RESULTS.md](TEST_RESULTS.md).
- The revised APK passed the reboot and uninstall recovery checks. Trebuchet's native transient setting was restored before the uninstall, and the verified APK was reinstalled.

## December 15 landscape reveal

- `checkpoint/pre-landscape-2026-12-15` captures HEAD and all nine existing working-tree edits before this fix.
- Reproduced the fullscreen landscape failure on Galaga with 0.3.1. Quickstep selected its reset consumer for the first swipe while immersive navigation was hidden. The taskbar already had the correct landscape width and sufficient icon capacity.
- Built and installed 0.3.2 with approval, and started a fresh Trebuchet process. The candidate registered the native taskbar reveal consumer around the reset consumer for eligible immersive landscape swipes. A single swipe unstashed the bar, but the final reverse-landscape capture found the surface still transparent and invisible to InputDispatcher.
- Built and signed 0.3.3 to test a one-pixel navigation source for the module's landscape taskbar when the native navigation source is empty. The source is scoped to the two landscape rotations. Device verification requires both a visible row and a successful icon tap. See [TEST_RESULTS.md](TEST_RESULTS.md) for measured results.

## Landscape fixes branch

- `checkpoint/landscape-mode-bug-fixes-base` preserves the 0.3.3 tree at `022ca8d`. The HTTPS push of `alpha_v3` lacked GitHub credentials. Continue with local commits as requested.
- `bfb108a` contains the validated 0.3.4 gesture fix. On Galaga, a short swipe revealed the bar over Settings and the longer swipe reached Home without arming an in-app reveal timeout.
- 0.3.6 keeps a fullscreen background press active, rearms the configured timer on release and preserves the app's fullscreen state after hide. Both landscape rotations, transparent mode, the native All Apps tap, and a portrait reveal were exercised. Normal app window types retain zero reservation when the native source is empty. See [TEST_RESULTS.md](TEST_RESULTS.md) for measurements and remaining scenarios.
- `checkpoint/landscape-mode-bug-fixes-verified` preserves 0.3.6. Fresh-process recovery passed and the module was re-enabled. A follow-up verified reveal with both split-screen panes visible in portrait and in landscape.

## Home status bar

- `checkpoint/pre-home-status-bar` preserves the branch at `57d6389`. Reproduced the hidden Home status bar on 0.3.6 and traced it to the explicit Home-window hide hook from 0.3.1. Removed the Home hook and its bookkeeping in 0.3.7.
- `checkpoint/home-status-bar-verified` tracks the validated 0.3.7 implementation. The signed APK is `app/build/outputs/apk/debug/app-debug.apk`. Galaga passed Home and immersive transitions, rotation, split-screen, bubbles, and stock recovery. The module and its original preferences were restored after reinstall. GitHub HTTPS still requires credentials for publication.

## First stable release

- `v0.3.7` marks the first stable release. The implementation and APK match the verified Home status bar checkpoint. The release commit updates the README for `main` and the measured device coverage.
- Local `main` contains the stable release and the branch workflow in `AGENTS.md`. The signed APK still matches the checksum in [TEST_RESULTS.md](TEST_RESULTS.md). GitHub publication is pending authenticated Git access for `main` and `v0.3.7` and release asset upload for the APK.
