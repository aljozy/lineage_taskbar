// SPDX-License-Identifier: GPL-3.0-only
package io.github.lineagetaskbar.enabler;

final class TaskbarPreferences {
    static final int TESTED_SDK = 37;
    static final String LAUNCHER_PACKAGE = "com.android.launcher3";
    static final String LAUNCHER_ACTIVITY = LAUNCHER_PACKAGE + ".uioverrides.QuickstepLauncher";
    static final String GROUP = "taskbar";
    static final String ENABLED = "enabled";
    static final String AUTO_HIDE = "auto_hide";
    static final String TRANSPARENT = "transparent";
    static final String LOG_TAG = "LineageTaskbar";

    private TaskbarPreferences() {}
}
