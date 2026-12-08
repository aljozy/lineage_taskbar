// SPDX-License-Identifier: GPL-3.0-only
package io.github.lineagetaskbar.enabler;

import android.app.Application;
import android.util.Log;

import java.util.ArrayDeque;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

public final class SettingsApplication extends Application {
    private final ArrayDeque<String> events = new ArrayDeque<>();
    XposedService service;
    Runnable onServiceChanged;

    @Override
    public void onCreate() {
        super.onCreate();
        XposedServiceHelper.registerListener(new XposedServiceHelper.OnServiceListener() {
            @Override
            public void onServiceBind(XposedService bound) {
                getMainExecutor().execute(() -> {
                    service = bound;
                    record(R.string.log_connected);
                    notifyServiceChanged();
                });
            }

            @Override
            public void onServiceDied(XposedService dead) {
                getMainExecutor().execute(() -> {
                    if (service == dead) {
                        service = null;
                        record(R.string.log_disconnected);
                        notifyServiceChanged();
                    }
                });
            }
        });
    }

    private void notifyServiceChanged() {
        if (onServiceChanged != null) {
            onServiceChanged.run();
        }
    }

    void record(int message) {
        String event = getString(message);
        if (events.size() == 20) {
            events.removeFirst();
        }
        events.addLast(event);
        Log.i(TaskbarPreferences.LOG_TAG, event);
    }

    String getEvents() {
        return String.join("\n", events);
    }
}
