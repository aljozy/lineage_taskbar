// SPDX-License-Identifier: GPL-3.0-only
package io.github.lineagetaskbar.enabler;

final class TaskbarPreferences {
    static final int TESTED_SDK = 37;
    static final String LAUNCHER_PACKAGE = "com.android.launcher3";
    static final String LAUNCHER_ACTIVITY = LAUNCHER_PACKAGE + ".uioverrides.QuickstepLauncher";
    static final String GROUP = "taskbar";
    static final String ENABLED = "enabled";
    static final String AUTO_HIDE = "auto_hide";
    static final String TIMEOUT_SECONDS = "timeout_seconds";
    static final int DEFAULT_TIMEOUT_SECONDS = 5;
    static final int MAX_TIMEOUT_SECONDS = 300;
    static final String BUBBLES_ON_TAP = "bubbles_on_tap";
    static final String TRANSPARENT = "transparent";
    static final String LOG_TAG = "LineageTaskbar";

    static int timeoutSeconds(android.content.SharedPreferences preferences) {
        int seconds = preferences.getInt(TIMEOUT_SECONDS, DEFAULT_TIMEOUT_SECONDS);
        return seconds >= 1 && seconds <= MAX_TIMEOUT_SECONDS ? seconds : DEFAULT_TIMEOUT_SECONDS;
    }

    private TaskbarPreferences() {}
}
