# Project progress

## Alpha v2

- `alpha_v1` is frozen at `8ff8702`. `alpha_v2` starts from that checkpoint.
- Galaga is on Android 17, LineageOS 24.0 and Vector API 102. Read-only baseline is 420 density, 1080 × 2392, gesture navigation and a hidden pill.
- After disabling Vector, the old Trebuchet PID still showed the taskbar. One approved restart produced a new PID and ROM taskbar state. The workspace cell, icon and hotseat metrics matched the pre-restart measurements.
- The first Alpha v2 build isolates device profiles from the homescreen and corrects native transient inset height. Hardware tests are pending the stability build installation and scope activation.
- No applicable installed REA skill was found. Reused the extracted launcher APK and existing JADX output. Local builds use `ANDROID_USER_HOME=$PWD/.local-signing`.

## Resume

1. Verify the private taskbar profile, homescreen layout and application insets on Galaga before adding visibility and transparency controls.
2. Verify Vector recovery, the master switch, and uninstallation with approved restart or reboot.
3. Preserve measured and pending cases in [TEST_RESULTS.md](TEST_RESULTS.md).
