# Project rules

- Implement only native taskbar enablement for LineageOS.
- Obtain approval before expanding project scope.
- Inspect the installed device classes before implementing hooks.
- Prefer existing upstream implementations and keep the codebase small and maintainable.
- Preserve global DPI and display configuration.
- Keep system APKs and system partitions intact.
- Keep all processing and logging local. Exclude Google services, telemetry and network permissions.
- Respect available system memory during all builds.
- Create Git restore points before significant modifications.
- Maintain the recovery procedure in the README.
- Obtain explicit approval before clearing launcher data or rebooting the device.
- Verify compatibility on an actual device before claiming it.
- Preserve upstream licensing and attribution.
