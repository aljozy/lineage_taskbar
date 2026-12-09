# Project progress

## Alpha v2

- `alpha_v1` is frozen at `8ff8702`. `alpha_v2` starts from that checkpoint.
- Galaga is on Android 17, LineageOS 24.0 and Vector API 102. Read-only baseline is 420 density, 1080 × 2392, gesture navigation and a hidden pill.
- After disabling Vector, the old Trebuchet PID still showed the taskbar. One approved restart produced a new PID and ROM taskbar state. The workspace cell, icon and hotseat metrics matched the pre-restart measurements.
- The signed 0.1.6 stability build is installed and active on Galaga. Home retained the stock phone profile and baseline grid metrics. The taskbar received a private profile. A short native swipe revealed the bar inside the settings app, and the navigation inset changed from 0 to 147 px. The foreground Flow app retained a 147 px bottom inset when Trebuchet had already reported 0 px. Build 0.1.7 copies the native cached providers before reuse so the WindowManager layout comparison can detect the change. Vector scope and transient-mode UI checks remain pending.
- Installed selected Token Optimizer, REA and UI/UX Pro Max skills. This session uses the project checkpoint, existing JADX output and filtered ADB evidence. The REA MCP server and CLI are unavailable here. Local builds use `ANDROID_USER_HOME=$PWD/.local-signing`.

## Resume

1. Verify 0.1.7 in Flow and the Vector scope screen with the pill hidden. Compare WindowManager navigation and tappable frames before and after native stash and reveal. Confirm bottom controls can be tapped, then proceed to visibility and transparency controls.
2. Verify Vector recovery, the master switch, and uninstallation with approved restart or reboot.
3. Preserve measured and pending cases in [TEST_RESULTS.md](TEST_RESULTS.md).
