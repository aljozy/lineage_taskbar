# Project progress

## Alpha v2

- `alpha_v1` is frozen at `8ff8702`. `alpha_v2` starts from that checkpoint.
- Galaga is on Android 17, LineageOS 24.0 and Vector API 102. Read-only baseline is 420 density, 1080 × 2392, gesture navigation and a hidden pill.
- After disabling Vector, the old Trebuchet PID still showed the taskbar. One approved restart produced a new PID and ROM taskbar state. The workspace cell, icon and hotseat metrics matched the pre-restart measurements.
- The signed 0.1.6 stability build is installed and active on Galaga. Home retained the stock phone profile and baseline grid metrics. The taskbar received a private profile. A short native swipe revealed the bar inside the settings app, and the navigation inset changed from 0 to 147 px. The foreground Flow app retained a 147 px bottom inset when Trebuchet had already reported 0 px. Build 0.1.7 is installed. It copies the native cached providers before reuse. In the pinned test, WindowManager gained a 147 px source on reveal and removed it after native stash. Vector scope and transient-mode UI checks remain pending. Version 0.2.0 adds the requested native hide control, auto-hide switch and transparent background. Its signed APK is 2,503,810 bytes and is installed on Galaga. Divider hide, native reveal, both auto-hide states and actual WindowManager inset updates passed.
- Installed selected Token Optimizer, REA and UI/UX Pro Max skills. This session uses the project checkpoint, existing JADX output and filtered ADB evidence. The REA MCP server and CLI are unavailable here. Local builds use `ANDROID_USER_HOME=$PWD/.local-signing`.

## Resume

1. Compare transparency in the same app with exclusive access to Galaga. Confirm Vector scope and Flow bottom controls remain tappable.
2. Verify Vector recovery, the master switch, and uninstallation with approved restart or reboot.
3. Preserve measured and pending cases in [TEST_RESULTS.md](TEST_RESULTS.md).
