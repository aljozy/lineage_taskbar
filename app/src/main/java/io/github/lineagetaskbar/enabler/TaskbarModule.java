// SPDX-License-Identifier: GPL-3.0-only
package io.github.lineagetaskbar.enabler;

import static io.github.lineagetaskbar.enabler.TaskbarPreferences.ENABLED;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.GROUP;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.LAUNCHER_PACKAGE;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.LOG_TAG;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.TESTED_SDK;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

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
    private final AtomicBoolean pinningLogged = new AtomicBoolean();
    private final AtomicBoolean windowSizeLogged = new AtomicBoolean();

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
            Class<?> preferences = Class.forName(LAUNCHER_PACKAGE + ".LauncherPrefs", false, loader);
            Class<?> constantItem = Class.forName(LAUNCHER_PACKAGE + ".ConstantItem", false, loader);
            Method getPreference = instanceMethod(preferences, "get", Object.class, constantItem);
            Class<?> item = Class.forName(LAUNCHER_PACKAGE + ".Item", false, loader);
            Method sharedPrefs = instanceMethod(preferences, "getSharedPrefs", SharedPreferences.class, item);
            Method preferenceKey = instanceMethod(item, "getSharedPrefKey", String.class);
            Field pinning = preferences.getDeclaredField("TASKBAR_PINNING");
            int pinningModifiers = pinning.getModifiers();
            if (pinning.getType() != constantItem || !Modifier.isPublic(pinningModifiers)
                    || !Modifier.isStatic(pinningModifiers) || !Modifier.isFinal(pinningModifiers)) {
                throw new NoSuchFieldException("TASKBAR_PINNING");
            }
            Field phone = publicInstanceField(properties, "isPhone", boolean.class);
            Field taskbarConfiguration = publicInstanceField(properties, "taskbarConfiguration", taskbar);
            Field present = publicInstanceField(taskbar, "isTaskbarPresent", boolean.class);
            Field gesture = publicInstanceField(configuration, "isGestureMode", boolean.class);
            Field external = publicInstanceField(configuration, "isExternalDisplay", boolean.class);
            Field multiDisplay = publicInstanceField(configuration, "isMultiDisplay", boolean.class);
            String taskbarPackage = LAUNCHER_PACKAGE + ".taskbar.";
            Class<?> taskbarContext = Class.forName(
                    taskbarPackage + "TaskbarActivityContext", false, loader);
            Class<?> taskbarProfile = Class.forName(PROFILE_PACKAGE + "TaskbarProfile", false, loader);
            Class<?> sharedState = Class.forName(taskbarPackage + "TaskbarSharedState", false, loader);
            Method init = instanceMethod(taskbarContext, "init", void.class,
                    sharedState, boolean.class, int.class);
            Method defaultSize = instanceMethod(taskbarContext, "getDefaultTaskbarWindowSize", int.class);
            Method pinned = instanceMethod(taskbarContext, "isPinnedTaskbar", boolean.class);
            Method phoneMode = instanceMethod(taskbarContext, "isPhoneMode", boolean.class);
            Method persistentProfile = instanceMethod(
                    taskbarContext, "getPersistentTaskbarProfile", taskbarProfile);
            Method transientMode = instanceMethod(taskbarContext, "isTransientTaskbar", boolean.class);
            Method transientProfile = instanceMethod(
                    taskbarContext, "getTransientTaskbarProfile", taskbarProfile);
            Method height = instanceMethod(taskbarProfile, "getHeight", int.class);
            Method bottomMargin = instanceMethod(taskbarProfile, "getBottomMargin", int.class);
            Class<?> stash = Class.forName(taskbarPackage + "TaskbarStashController", false, loader);
            Method allowStash = instanceMethod(stash, "shouldAllowTaskbarToAutoStash", boolean.class);
            Field activity = publicInstanceField(stash, "mActivity", taskbarContext);
            Class<?> pinningController = Class.forName(
                    taskbarPackage + "TaskbarPinningController", false, loader);
            Method togglePin = instanceMethod(
                    pinningController, "recreateTaskbarAndUpdatePinningValue", void.class);
            Method taskbarAllowsStash = instanceMethod(
                    taskbarContext, "shouldAllowTaskbarToAutoStash", boolean.class);
            Class<?> apiProxy = Class.forName(taskbarPackage + "TaskbarApiProxy", false, loader);
            Method proxyAllowsStash = instanceMethod(
                    apiProxy, "shouldAllowTaskbarToAutoStash", boolean.class);
            Method cornerRadius = instanceMethod(taskbarContext, "getCornerRadius", int.class);
            present.setAccessible(true);

            if ((getFrameworkProperties() & PROP_CAP_REMOTE) == 0) {
                log(Log.WARN, LOG_TAG, "Framework remote preferences are unavailable.");
                return;
            }
            if (!getRemotePreferences(GROUP).getBoolean(ENABLED, false)) {
                log(Log.INFO, LOG_TAG, "Launcher signature verified. Enable Taskbar is off.");
                return;
            }

            deoptimizeModeCallers(loader, display, properties, taskbarContext,
                    init, togglePin, taskbarAllowsStash, proxyAllowsStash);

            // Default to the native pinned bar until the user chooses a mode in Trebuchet.
            HookHandle pinningHook = hook(getPreference)
                    .setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
                        Object original = chain.proceed();
                        if (Boolean.FALSE.equals(original) && availabilityApplied.get()
                                && !hookFailed.get()) {
                            try {
                                Object preference = chain.getArg(0);
                                if (preference == pinning.get(null)) {
                                    SharedPreferences stored = (SharedPreferences) sharedPrefs.invoke(
                                            chain.getThisObject(), preference);
                                    if (!stored.contains((String) preferenceKey.invoke(preference))) {
                                        if (pinningLogged.compareAndSet(false, true)) {
                                            log(Log.INFO, LOG_TAG, "Selected initial native pinned mode.");
                                        }
                                        return true;
                                    }
                                }
                            } catch (ReflectiveOperationException | RuntimeException error) {
                                logHookFailure(error);
                            }
                        }
                        return original;
                    });
            HookHandle windowHook = null;
            HookHandle stashHook = null;
            try {
                // The stock auto-stash check still excludes phone profiles from transient mode.
                stashHook = hook(allowStash)
                        .setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
                            Object original = chain.proceed();
                            if (!Boolean.FALSE.equals(original) || !availabilityApplied.get()
                                    || hookFailed.get()) {
                                return original;
                            }
                            try {
                                Object context = activity.get(chain.getThisObject());
                                if (Boolean.FALSE.equals(phoneMode.invoke(context))
                                        && Boolean.TRUE.equals(transientMode.invoke(context))) {
                                    return true;
                                }
                            } catch (ReflectiveOperationException | RuntimeException error) {
                                logHookFailure(error);
                            }
                            return original;
                        });
                // LineageOS returns a zero-size window when its navigation hint is hidden.
                // Use the native profile dimensions without touching the hint or handle.
                windowHook = hook(defaultSize)
                        .setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
                            Object original = chain.proceed();
                            if (!Integer.valueOf(0).equals(original) || !availabilityApplied.get()
                                    || hookFailed.get()) {
                                return original;
                            }
                            Object context = chain.getThisObject();
                            try {
                                boolean transientBar = Boolean.TRUE.equals(transientMode.invoke(context));
                                if (Boolean.FALSE.equals(phoneMode.invoke(context))
                                        && (transientBar || Boolean.TRUE.equals(pinned.invoke(context)))) {
                                    Method getProfile = transientBar ? transientProfile : persistentProfile;
                                    Object profile = getProfile.invoke(context);
                                    if (profile != null) {
                                        int barHeight = (int) height.invoke(profile);
                                        if (barHeight > 0) {
                                            if (windowSizeLogged.compareAndSet(false, true)) {
                                                log(Log.INFO, LOG_TAG,
                                                        "Sized native taskbar window with the gesture pill hidden.");
                                            }
                                            return barHeight + (transientBar
                                                    ? 2 * (int) bottomMargin.invoke(profile)
                                                    : (int) cornerRadius.invoke(context));
                                        }
                                    }
                                }
                            } catch (ReflectiveOperationException | RuntimeException error) {
                                logHookFailure(error);
                            }
                            return original;
                        });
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
                log(Log.INFO, LOG_TAG, "Installed launcher taskbar availability, native modes and window size hooks.");
            } catch (RuntimeException | LinkageError error) {
                if (windowHook != null) {
                    windowHook.unhook();
                }
                if (stashHook != null) {
                    stashHook.unhook();
                }
                pinningHook.unhook();
                throw error;
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            log(Log.WARN, LOG_TAG, "Taskbar hook unavailable: " + error.getClass().getSimpleName());
        }
    }

    private void deoptimizeModeCallers(ClassLoader loader, Class<?> display, Class<?> properties,
            Class<?> context, Executable... entryPoints) throws ReflectiveOperationException {
        String taskbarPackage = LAUNCHER_PACKAGE + ".taskbar.";
        Class<?> mode = Class.forName(LAUNCHER_PACKAGE + ".util.TaskbarModeUtil", false, loader);
        Class<?> evaluator = Class.forName(
                taskbarPackage + "customization.TaskbarFeatureEvaluator", false, loader);
        Class<?> profile = Class.forName(LAUNCHER_PACKAGE + ".DeviceProfile", false, loader);
        Executable[] callers = {
                instanceMethod(mode, "isPinned", boolean.class, display),
                instanceMethod(mode, "isTransient", boolean.class, display),
                instanceMethod(evaluator, "isPinned", boolean.class),
                instanceMethod(evaluator, "isTransient", boolean.class),
                profile.getDeclaredConstructor(
                        Class.forName(LAUNCHER_PACKAGE + ".InvariantDeviceProfile", false, loader),
                        display, properties,
                        Class.forName(LAUNCHER_PACKAGE + ".DeviceProfile$ViewScaleProvider", false, loader),
                        Consumer.class,
                        Class.forName(LAUNCHER_PACKAGE + ".InvariantDeviceProfile$DisplayOptionSpec",
                                false, loader)),
                context.getDeclaredConstructor(int.class, Context.class, Context.class, profile,
                        Class.forName(taskbarPackage + "TaskbarNavButtonController", false, loader),
                        Class.forName("com.android.systemui.unfold.util.ScopedUnfoldTransitionProgressProvider",
                                false, loader),
                        boolean.class, int.class,
                        Class.forName("com.android.quickstep.SystemUiProxy", false, loader),
                        Class.forName("com.android.systemui.shared.system.ActivityManagerWrapper",
                                false, loader),
                        Class.forName("com.android.wm.shell.shared.desktopmode.DesktopState", false, loader))
        };
        // Precompiled callers can embed the unhooked preference read in their machine code.
        for (Executable caller : callers) {
            requireDeoptimization(caller);
        }
        for (Executable entryPoint : entryPoints) {
            requireDeoptimization(entryPoint);
        }
    }

    private void requireDeoptimization(Executable caller) {
        if (!deoptimize(caller)) {
            throw new IllegalStateException("Could not deoptimize " + caller.getName());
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
