// SPDX-License-Identifier: GPL-3.0-only
package io.github.lineagetaskbar.enabler;

import static io.github.lineagetaskbar.enabler.TaskbarPreferences.AUTO_HIDE;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.BUBBLES_ON_TAP;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.ENABLED;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.TRANSPARENT;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.GROUP;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.LAUNCHER_ACTIVITY;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.LAUNCHER_PACKAGE;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.TESTED_SDK;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import io.github.libxposed.service.XposedService;

public final class MainActivity extends Activity {
    private final Runnable serviceChanged = this::refresh;
    private SettingsApplication settings;
    private SharedPreferences preferences;
    private TextView compatibility;
    private TextView framework;
    private TextView feedback;
    private Switch enableTaskbar;
    private Switch autoHide;
    private Button timeout;
    private Switch transparent;
    private Switch bubblesOnTap;
    private Button restartLauncher;
    private boolean updatingSwitch;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        settings = (SettingsApplication) getApplication();

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(24);
        content.setPadding(padding, padding, padding, padding);
        scroll.addView(content);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets safe = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        setContentView(scroll);

        TextView title = addText(content, 26);
        title.setAccessibilityHeading(true);
        title.setText(R.string.app_name);
        addText(content, 14).setText(getString(R.string.app_version, BuildConfig.VERSION_NAME));
        compatibility = addText(content, 16);
        framework = addText(content, 16);

        enableTaskbar = addSwitch(content, R.string.enable_taskbar, ENABLED);
        autoHide = addSwitch(content, R.string.auto_hide_taskbar, AUTO_HIDE);
        timeout = new Button(this);
        timeout.setMinHeight(dp(48));
        timeout.setOnClickListener(view -> showTimeoutDialog());
        content.addView(timeout);
        transparent = addSwitch(content, R.string.transparent_taskbar, TRANSPARENT);
        bubblesOnTap = addSwitch(content, R.string.bubbles_on_tap, BUBBLES_ON_TAP);
        addText(content, 14).setText(R.string.bubbles_compatibility);
        addText(content, 14).setText(R.string.hide_reveal_taskbar);

        restartLauncher = new Button(this);
        restartLauncher.setText(R.string.restart_launcher);
        restartLauncher.setOnClickListener(view -> showRestartInstructions());
        content.addView(restartLauncher);

        Button logs = new Button(this);
        logs.setText(R.string.view_logs);
        logs.setOnClickListener(view -> showLogs());
        content.addView(logs);

        feedback = addText(content, 14);
        feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    }

    @Override
    protected void onStart() {
        super.onStart();
        settings.onServiceChanged = serviceChanged;
        refresh();
    }

    @Override
    protected void onStop() {
        if (settings.onServiceChanged == serviceChanged) {
            settings.onServiceChanged = null;
        }
        super.onStop();
    }

    private void refresh() {
        ResolveInfo home = getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                PackageManager.MATCH_DEFAULT_ONLY);
        boolean supported = Build.VERSION.SDK_INT == TESTED_SDK
                && home != null && home.activityInfo != null
                && LAUNCHER_PACKAGE.equals(home.activityInfo.packageName)
                && LAUNCHER_ACTIVITY.equals(home.activityInfo.name);
        compatibility.setText(supported ? R.string.launcher_match : R.string.launcher_unsupported);
        restartLauncher.setVisibility(supported ? View.VISIBLE : View.GONE);

        preferences = null;
        boolean checked = false;
        boolean auto = true;
        boolean clearBackground = false;
        boolean bubbleTap = false;
        int seconds = TaskbarPreferences.DEFAULT_TIMEOUT_SECONDS;
        XposedService service = settings.service;
        try {
            if (service == null) {
                framework.setText(R.string.xposed_waiting);
            } else if ((service.getFrameworkProperties() & XposedService.PROP_CAP_REMOTE) == 0) {
                framework.setText(R.string.xposed_remote_unavailable);
            } else if (!service.getScope().contains(LAUNCHER_PACKAGE)) {
                framework.setText(R.string.xposed_scope_missing);
            } else {
                framework.setText(getString(R.string.xposed_connected,
                        service.getFrameworkName(), service.getApiVersion()));
                SharedPreferences remote = service.getRemotePreferences(GROUP);
                checked = remote.getBoolean(ENABLED, false);
                auto = remote.getBoolean(AUTO_HIDE, true);
                clearBackground = remote.getBoolean(TRANSPARENT, false);
                bubbleTap = remote.getBoolean(BUBBLES_ON_TAP, false);
                seconds = TaskbarPreferences.timeoutSeconds(remote);
                preferences = remote;
            }
        } catch (RuntimeException error) {
            framework.setText(R.string.xposed_read_failed);
            settings.record(R.string.xposed_read_failed);
        }
        updatingSwitch = true;
        enableTaskbar.setChecked(checked);
        enableTaskbar.setEnabled(supported && preferences != null);
        autoHide.setChecked(auto);
        transparent.setChecked(clearBackground);
        bubblesOnTap.setChecked(bubbleTap);
        timeout.setText(getString(R.string.taskbar_timeout_value, seconds));
        updateDependentSettings();
        updatingSwitch = false;
    }

    private Switch addSwitch(LinearLayout parent, int label, String key) {
        Switch toggle = new Switch(this);
        toggle.setText(label);
        toggle.setMinHeight(dp(56));
        toggle.setOnCheckedChangeListener((button, checked) -> {
            if (!updatingSwitch) {
                savePreference(key, checked);
            }
        });
        parent.addView(toggle);
        return toggle;
    }

    private void updateDependentSettings() {
        boolean available = enableTaskbar.isEnabled() && enableTaskbar.isChecked();
        autoHide.setEnabled(available);
        transparent.setEnabled(available);
        bubblesOnTap.setEnabled(available);
        timeout.setEnabled(available && autoHide.isChecked());
    }

    private void savePreference(String key, boolean enabled) {
        try {
            if (preferences != null && preferences.edit().putBoolean(key, enabled).commit()) {
                if (ENABLED.equals(key)) {
                    settings.record(enabled ? R.string.log_enabled : R.string.log_disabled);
                }
                updateDependentSettings();
                feedback.setText(AUTO_HIDE.equals(key) || BUBBLES_ON_TAP.equals(key)
                        ? R.string.preference_saved_live : R.string.preference_saved);
                return;
            }
        } catch (RuntimeException error) {
            // Restore the actual preference after a failed framework call.
        }
        settings.record(R.string.preference_failed);
        refresh();
        feedback.setText(R.string.preference_failed);
    }

    private void showTimeoutDialog() {
        SharedPreferences stored = preferences;
        if (stored == null) {
            return;
        }
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setSingleLine(true);
        input.setHint(R.string.taskbar_timeout_seconds);
        input.setText(Integer.toString(TaskbarPreferences.timeoutSeconds(stored)));
        input.setSelectAllOnFocus(true);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.taskbar_timeout_title)
                .setView(input)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null)
                .create();
        dialog.setOnShowListener(shown -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    int seconds;
                    try {
                        seconds = Integer.parseInt(input.getText().toString().trim());
                    } catch (NumberFormatException error) {
                        input.setError(getString(R.string.taskbar_timeout_invalid));
                        return;
                    }
                    if (seconds < 1 || seconds > TaskbarPreferences.MAX_TIMEOUT_SECONDS) {
                        input.setError(getString(R.string.taskbar_timeout_invalid));
                        return;
                    }
                    try {
                        if (stored == preferences && stored.edit()
                                .putInt(TaskbarPreferences.TIMEOUT_SECONDS, seconds).commit()) {
                            timeout.setText(getString(R.string.taskbar_timeout_value, seconds));
                            feedback.setText(R.string.preference_saved_live);
                            dialog.dismiss();
                            return;
                        }
                    } catch (RuntimeException error) {
                        // The framework connection can close while this dialog is open.
                    }
                    input.setError(getString(R.string.preference_failed));
                }));
        dialog.show();
    }

    private void showRestartInstructions() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.restart_launcher)
                .setMessage(R.string.restart_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.open_app_info, (dialog, which) ->
                        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", LAUNCHER_PACKAGE, null))))
                .show();
    }

    private void showLogs() {
        String events = settings.getEvents();
        String hint = getString(R.string.log_hint);
        new AlertDialog.Builder(this)
                .setTitle(R.string.view_logs)
                .setMessage(events.isEmpty() ? hint : events + "\n\n" + hint)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private TextView addText(LinearLayout parent, int size) {
        TextView text = new TextView(this);
        text.setTextSize(size);
        text.setPadding(0, 0, 0, dp(12));
        parent.addView(text);
        return text;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
