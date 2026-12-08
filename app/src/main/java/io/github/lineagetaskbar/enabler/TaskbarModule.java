// SPDX-License-Identifier: GPL-3.0-only
package io.github.lineagetaskbar.enabler;

import static io.github.lineagetaskbar.enabler.TaskbarPreferences.ENABLED;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.GROUP;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.LAUNCHER_PACKAGE;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.LOG_TAG;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.TESTED_SDK;

import android.os.Build;
import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedModule;

/**
 * Uses the Pixel Taskbar Enabler approach of enabling native launcher taskbar availability.
 * The verified Trebuchet factory supplies the configuration before the profile computes sizes.
 */
public final class TaskbarModule extends XposedModule {
    private static final String PROFILE_PACKAGE = LAUNCHER_PACKAGE + ".deviceprofile.";

    private String process;
    private final AtomicBoolean hookFailed = new AtomicBoolean();
    private final AtomicBoolean availabilityApplied = new AtomicBoolean();

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        process = param.getProcessName();
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        if (!param.isFirstPackage() || !LAUNCHER_PACKAGE.equals(param.getPackageName())
                || !LAUNCHER_PACKAGE.equals(process)) {
            return;
        }
        if (Build.VERSION.SDK_INT != TESTED_SDK) {
            log(Log.WARN, LOG_TAG, "Unsupported Android SDK. Native launcher behavior retained.");
            return;
        }
        try {
            ClassLoader loader = param.getClassLoader();
            Class<?> factory = Class.forName(PROFILE_PACKAGE + "DeviceProperties$Factory", false, loader);
            Class<?> properties = Class.forName(PROFILE_PACKAGE + "DeviceProperties", false, loader);
            Class<?> configuration = Class.forName(PROFILE_PACKAGE + "DeviceConfiguration", false, loader);
            Class<?> taskbar = Class.forName(PROFILE_PACKAGE + "TaskbarConfiguration", false, loader);
            Class<?> display = Class.forName(LAUNCHER_PACKAGE + ".display.LauncherDisplayInfo", false, loader);
            Class<?> bounds = Class.forName(LAUNCHER_PACKAGE + ".util.WindowBounds", false, loader);
            Method create = instanceMethod(factory, "createDeviceProperties", properties,
                    display, bounds, configuration, boolean.class);
            Class<?> profile = Class.forName(LAUNCHER_PACKAGE + ".DeviceProfile", false, loader);
            Class<?> uiState = Class.forName(
                    LAUNCHER_PACKAGE + ".taskbar.TaskbarUiState", false, loader);
            Method transientCheck = instanceMethod(uiState, "isTransientTaskbar", boolean.class);
            Method getDeviceProperties = instanceMethod(profile, "getDeviceProperties", properties);
            Field nativeTransient = publicInstanceField(uiState, "_isTaskbarTransient", boolean.class);
            Field primary = publicInstanceField(uiState, "isPrimaryDisplay", boolean.class);
            Field uiProfile = publicInstanceField(uiState, "_deviceProfile", profile);
            Field phone = publicInstanceField(properties, "isPhone", boolean.class);
            Field taskbarConfiguration = publicInstanceField(properties, "taskbarConfiguration", taskbar);
            Field present = publicInstanceField(taskbar, "isTaskbarPresent", boolean.class);
            Field gesture = publicInstanceField(configuration, "isGestureMode", boolean.class);
            Field external = publicInstanceField(configuration, "isExternalDisplay", boolean.class);
            Field multiDisplay = publicInstanceField(configuration, "isMultiDisplay", boolean.class);
            present.setAccessible(true);

            if ((getFrameworkProperties() & PROP_CAP_REMOTE) == 0) {
                log(Log.WARN, LOG_TAG, "Framework remote preferences are unavailable.");
                return;
            }
            if (!getRemotePreferences(GROUP).getBoolean(ENABLED, false)) {
                log(Log.INFO, LOG_TAG, "Launcher signature verified. Enable Taskbar is off.");
                return;
            }

            // Trebuchet's stash controller reads this taskbar-only state before handling a swipe.
            HookHandle gestureHook = hook(transientCheck)
                    .setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
                        Object original = chain.proceed();
                        if (!Boolean.FALSE.equals(original) || !availabilityApplied.get() || hookFailed.get()) {
                            return original;
                        }
                        Object state = chain.getThisObject();
                        try {
                            if (nativeTransient.getBoolean(state) && primary.getBoolean(state)) {
                                Object profileProperties = getDeviceProperties.invoke(uiProfile.get(state));
                                if (phone.getBoolean(profileProperties)
                                        && present.getBoolean(taskbarConfiguration.get(profileProperties))) {
                                    return true;
                                }
                            }
                        } catch (ReflectiveOperationException | RuntimeException error) {
                            logHookFailure(error);
                        }
                        return original;
                    });
            try {
                hook(create).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
                    Object result = chain.proceed();
                    if (hookFailed.get() || !properties.isInstance(result)
                            || !Boolean.TRUE.equals(chain.getArg(3))) {
                        return result;
                    }
                    Object settings = chain.getArg(2);
                    try {
                        if (phone.getBoolean(result) && gesture.getBoolean(settings)
                                && !external.getBoolean(settings) && !multiDisplay.getBoolean(settings)) {
                            Object nativeTaskbar = taskbarConfiguration.get(result);
                            if (!present.getBoolean(nativeTaskbar)) {
                                present.setBoolean(nativeTaskbar, true);
                                if (availabilityApplied.compareAndSet(false, true)) {
                                    log(Log.INFO, LOG_TAG, "Enabled native taskbar availability on a phone profile.");
                                }
                            }
                        }
                    } catch (IllegalAccessException | RuntimeException error) {
                        logHookFailure(error);
                    }
                    return result;
                });
                log(Log.INFO, LOG_TAG, "Installed launcher taskbar availability and transient gesture hooks.");
            } catch (RuntimeException | LinkageError error) {
                gestureHook.unhook();
                throw error;
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            log(Log.WARN, LOG_TAG, "Taskbar hook unavailable: " + error.getClass().getSimpleName());
        }
    }

    private void logHookFailure(Exception error) {
        if (hookFailed.compareAndSet(false, true)) {
            log(Log.WARN, LOG_TAG, "Taskbar hooks stopped: " + error.getClass().getSimpleName());
        }
    }

    private static Method instanceMethod(Class<?> owner, String name, Class<?> returnType,
            Class<?>... parameters) throws NoSuchMethodException {
        Method method = owner.getDeclaredMethod(name, parameters);
        int modifiers = method.getModifiers();
        if (method.getReturnType() != returnType || !Modifier.isPublic(modifiers)
                || Modifier.isStatic(modifiers)) {
            throw new NoSuchMethodException(name);
        }
        return method;
    }

    private static Field publicInstanceField(Class<?> owner, String name, Class<?> type)
            throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        int modifiers = field.getModifiers();
        if (field.getType() != type || !Modifier.isPublic(modifiers) || Modifier.isStatic(modifiers)) {
            throw new NoSuchFieldException(name);
        }
        return field;
    }
}
