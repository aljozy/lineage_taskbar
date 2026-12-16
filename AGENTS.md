# Project rules

- Keep this a lightweight, single-feature module for Trebuchet's native LineageOS taskbar. Preserve the gesture-pill preference and global display configuration. Obtain approval before expanding scope.
- Keep source references read-only. Preserve upstream attribution and licensing. Keep system APKs, system partitions, and launcher data intact. Obtain approval before installing or uninstalling an APK, restarting a device process, or rebooting. Keep the recovery procedure in the README.
- Keep preferences, processing and diagnostics local. Exclude Google services, telemetry, network permissions, and unnecessary dependencies or background work.
- Keep taskbar changes in memory and scoped to taskbar-owned profiles and windows. Preserve the launcher’s grid, dock and saved data. Verify recovery in a fresh Trebuchet process.
- Verify compatibility on the physical device before claiming it. Record unperformed or incomplete tests accurately.

## Branch and release workflow

- Use a temporary branch from `main` for each feature request or bug fix.
- Merge verified changes into `main` and push stable builds from `main`.

## Session startup and checkpoints

1. Read this file and `docs/PROGRESS.md`. Check `git status` and recent commits.
2. Resume from the last checkpoint. Read relevant sections of `docs/ANALYSIS.md` as needed. Revisit completed analysis when the ROM, source, or implementation changes.
3. Create Git restore points before significant changes. Update `docs/PROGRESS.md` for state, blockers and next steps, `docs/ANALYSIS.md` for verified symbols and hook decisions, and `docs/TEST_RESULTS.md` for measured outcomes. Edit them incrementally.

## Analysis and implementation

- Discover installed skills before development. Read and use applicable REA instructions for APK analysis, hook discovery and planning, including `rea-tool-design` when available and relevant. Reuse existing tools. Establish necessity before installing a skill or cloning a repository. Avoid executing untrusted external scripts.
- Trace the upstream enablement hooks, locate their Trebuchet equivalents, verify them against the installed APK, and implement the minimum supported change. Build, test, and investigate observed failures. Examine other launcher features, SystemUI or framework services only to resolve a concrete taskbar dependency.
- Use `rg`, `git grep`, `find`, targeted reads and Git diffs. Keep whole repositories and full APK decompilation out of conversation, reuse established findings, and filter ADB and Xposed logs to relevant processes, tags or exceptions. Keep updates concise without skipping compatibility or safety checks.
- Recheck memory and disk before heavy work. Reuse the installed SDK, tools and caches. Run one memory-intensive operation at a time. Limit Gradle to two workers and a 1536 MiB heap with parallel execution disabled. Use the physical device and decompile only required APKs. Obtain approval before large downloads or system changes.
