// SPDX-License-Identifier: GPL-3.0-only
package io.github.lineagetaskbar.enabler;

import static io.github.lineagetaskbar.enabler.TaskbarPreferences.AUTO_HIDE;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.BUBBLES_ON_TAP;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.ENABLED;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.TRANSPARENT;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.GROUP;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.LAUNCHER_PACKAGE;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.LOG_TAG;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.TESTED_SDK;

import android.animation.Animator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.RectF;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.IInterface;
import android.os.Parcel;
import android.os.Parcelable;
import android.os.Process;
import android.os.SystemClock;
import android.os.UserHandle;
import android.util.AttributeSet;
import android.util.Log;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import io.github.libxposed.api.XposedModule;

/**
 * Uses the Pixel Taskbar Enabler approach of enabling native launcher taskbar availability.
 * The verified Trebuchet factory supplies the configuration before the profile computes sizes.
 */
public final class TaskbarModule extends XposedModule {
    private static final int DEFAULT_APP_SLOTS = 5;
    private static final int TASKBAR_CONTROL_SLOTS = 2;
    // QuickStepContract.SYSUI_STATE_NAV_BAR_HIDDEN on the verified Trebuchet build.
    private static final long NAV_BAR_HIDDEN = 1L << 1;

    private static final String PROFILE_PACKAGE = LAUNCHER_PACKAGE + ".deviceprofile.";

    private String process;
    private final AtomicBoolean hookFailed = new AtomicBoolean();
    private final ThreadLocal<ProfileRequest> profileRequest = new ThreadLocal<>();
    private final ThreadLocal<Boolean> buildingTaskbarProfile = new ThreadLocal<>();
    private final Set<Object> privateProfiles = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<>()));
    private final Set<Object> taskbarContexts = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<>()));
    private final AtomicBoolean availabilityLogged = new AtomicBoolean();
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
        List<HookHandle> installed = new ArrayList<>();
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
            Class<?> profile = Class.forName(LAUNCHER_PACKAGE + ".DeviceProfile", false, loader);
            Class<?> invariantProfile = Class.forName(
                    LAUNCHER_PACKAGE + ".InvariantDeviceProfile", false, loader);
            Class<?> manager = Class.forName(taskbarPackage + "TaskbarManagerImpl", false, loader);
            Class<?> displayResource = Class.forName(
                    taskbarPackage + "PerDisplayTaskbarResource", false, loader);
            Method recreate = instanceMethod(manager, "recreateTaskbarForDisplay", void.class,
                    displayResource, int.class, String.class);
            Method getWindowContext = instanceMethod(
                    displayResource, "getWindowContext", Context.class);
            Method getDisplayId = instanceMethod(displayResource, "getDisplayId", int.class);
            Method getProfile = instanceMethod(invariantProfile, "getDeviceProfile", profile, Context.class);
            Method copy = instanceMethod(profile, "copy", profile);
            Method profileProperties = instanceMethod(profile, "getDeviceProperties", properties);
            Method apply = instanceMethod(taskbarContext, "applyDeviceProfile", void.class, profile);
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
            SharedPreferences modulePreferences = getRemotePreferences(GROUP);
            if (!modulePreferences.getBoolean(ENABLED, false)) {
                log(Log.INFO, LOG_TAG, "Launcher signature verified. Enable Taskbar is off.");
                return;
            }

            deoptimizeModeCallers(loader, display, properties, taskbarContext,
                    recreate, init, togglePin, taskbarAllowsStash, proxyAllowsStash);

            // The manager consumes a private profile. The invariant profile cache remains stock.
            installed.add(hook(recreate).setExceptionMode(ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object resource = chain.getArg(0);
                        if ((int) getDisplayId.invoke(resource) != 0) {
                            return chain.proceed();
                        }
                        ProfileRequest previous = profileRequest.get();
                        profileRequest.set(new ProfileRequest(getWindowContext.invoke(resource)));
                        try {
                            return chain.proceed();
                        } finally {
                            if (previous == null) {
                                profileRequest.remove();
                            } else {
                                profileRequest.set(previous);
                            }
                        }
                    }));

            installed.add(hook(getProfile).setExceptionMode(ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object original = chain.proceed();
                        ProfileRequest request = profileRequest.get();
                        if (request == null || request.window != chain.getArg(0)
                                || !profile.isInstance(original) || hookFailed.get()) {
                            return original;
                        }
                        Boolean previous = buildingTaskbarProfile.get();
                        try {
                            Object originalProperties = profileProperties.invoke(original);
                            Object originalTaskbar = taskbarConfiguration.get(originalProperties);
                            if (!phone.getBoolean(originalProperties) || present.getBoolean(originalTaskbar)) {
                                return original;
                            }
                            buildingTaskbarProfile.set(true);
                            Object result = copy.invoke(original);
                            Object copiedProperties = profileProperties.invoke(result);
                            if (result != original
                                    && present.getBoolean(taskbarConfiguration.get(copiedProperties))) {
                                privateProfiles.add(result);
                                request.enabled = true;
                                if (availabilityLogged.compareAndSet(false, true)) {
                                    log(Log.INFO, LOG_TAG, "Created a private phone taskbar profile.");
                                }
                                return result;
                            }
                        } catch (ReflectiveOperationException | RuntimeException error) {
                            logHookFailure(error);
                        } finally {
                            restoreProfileBuild(previous);
                        }
                        return original;
                    }));

            installed.add(hook(apply).setExceptionMode(ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        if (!privateProfiles.contains(chain.getArg(0)) || hookFailed.get()) {
                            return chain.proceed();
                        }
                        taskbarContexts.add(chain.getThisObject());
                        Boolean previous = buildingTaskbarProfile.get();
                        buildingTaskbarProfile.set(true);
                        try {
                            return chain.proceed();
                        } finally {
                            restoreProfileBuild(previous);
                        }
                    }));

            // Default to the native pinned bar until the user chooses a mode in Trebuchet.
            installed.add(hook(getPreference)
                    .setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
                        Object original = chain.proceed();
                        ProfileRequest request = profileRequest.get();
                        if (Boolean.FALSE.equals(original) && request != null
                                && (request.enabled || Boolean.TRUE.equals(buildingTaskbarProfile.get()))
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
                    }));

            // Reuse native stashing and bottom-edge reveal for the private phone taskbar.
            installed.add(hook(allowStash)
                        .setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
                            Object original = chain.proceed();
                            if (!Boolean.FALSE.equals(original) || hookFailed.get()) {
                                return original;
                            }
                            try {
                                Object context = activity.get(chain.getThisObject());
                                if (ownsTaskbar(context)
                                        && Boolean.FALSE.equals(phoneMode.invoke(context))) {
                                    return true;
                                }
                            } catch (ReflectiveOperationException | RuntimeException error) {
                                logHookFailure(error);
                            }
                            return original;
                        }));

            // LineageOS returns a zero-size window when its navigation hint is hidden.
                // Use the native profile dimensions without touching the hint or handle.
            installed.add(hook(defaultSize)
                        .setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
                            Object original = chain.proceed();
                            if (!Integer.valueOf(0).equals(original) || !ownsTaskbar(chain.getThisObject())) {
                                return original;
                            }
                            Object context = chain.getThisObject();
                            try {
                                boolean transientBar = Boolean.TRUE.equals(transientMode.invoke(context));
                                if (Boolean.FALSE.equals(phoneMode.invoke(context))
                                        && (transientBar || Boolean.TRUE.equals(pinned.invoke(context)))) {
                                    Method variant = transientBar ? transientProfile : persistentProfile;
                                    Object dimensions = variant.invoke(context);
                                    if (dimensions != null) {
                                        int barHeight = (int) height.invoke(dimensions);
                                        if (barHeight > 0) {
                                            if (windowSizeLogged.compareAndSet(false, true)) {
                                                log(Log.INFO, LOG_TAG,
                                                        "Sized native taskbar window with the gesture pill hidden.");
                                            }
                                            return barHeight + (transientBar
                                                    ? 2 * (int) bottomMargin.invoke(dimensions)
                                                    : (int) cornerRadius.invoke(context));
                                        }
                                    }
                                }
                            } catch (ReflectiveOperationException | RuntimeException error) {
                                logHookFailure(error);
                            }
                            return original;
                        }));

            installed.add(hook(create).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
                    Object result = chain.proceed();
                    if (!Boolean.TRUE.equals(buildingTaskbarProfile.get())
                            || hookFailed.get() || !properties.isInstance(result)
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
                            }
                        }
                    } catch (IllegalAccessException | RuntimeException error) {
                        logHookFailure(error);
                    }
                    return result;
                }));
            stopSharedProfileUpdates(loader, taskbarPackage, profile, taskbarContext, installed);
            boolean transparent = modulePreferences.getBoolean(TRANSPARENT, false);
            installInsets(loader, taskbarPackage, stash, activity, pinned, transparent, installed);
            installIconCapacity(loader, taskbarPackage, taskbarContext, profile, properties, installed);
            installVisibility(loader, taskbarPackage, taskbarContext, stash, activity,
                    transientMode, modulePreferences, installed);
            installLandscapeReveal(loader, taskbarPackage, taskbarContext, installed);
            if (transparent) {
                installTransparency(loader, taskbarPackage, taskbarContext, installed);
            }
            try {
                installBubbleTap(loader, taskbarPackage, taskbarContext, stash, modulePreferences);
            } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
                log(Log.WARN, LOG_TAG, "Native app bubble shortcut unavailable.");
            }
            List<HookHandle> homeHooks = new ArrayList<>();
            try {
                installHomeStatusBar(loader, homeHooks);
                installed.addAll(homeHooks);
            } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
                for (HookHandle handle : homeHooks) {
                    handle.unhook();
                }
                log(Log.WARN, LOG_TAG, "Home status bar control unavailable.");
            }
            log(Log.INFO, LOG_TAG, "Installed isolated launcher taskbar hooks.");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            for (int i = installed.size() - 1; i >= 0; i--) {
                installed.get(i).unhook();
            }
            log(Log.WARN, LOG_TAG, "Taskbar hook unavailable: " + error.getClass().getSimpleName());
        }
    }

    private static final class ProfileRequest {
        final Object window;
        boolean enabled;

        ProfileRequest(Object window) {
            this.window = window;
        }
    }

    private void restoreProfileBuild(Boolean previous) {
        if (previous == null) {
            buildingTaskbarProfile.remove();
        } else {
            buildingTaskbarProfile.set(previous);
        }
    }

    private boolean ownsTaskbar(Object context) {
        return context != null && !hookFailed.get() && taskbarContexts.contains(context);
    }

    private void installLandscapeReveal(ClassLoader loader, String taskbarPackage,
            Class<?> taskbarContext, List<HookHandle> installed) throws ReflectiveOperationException {
        String quickstep = "com.android.quickstep.";
        String system = "com.android.systemui.shared.system.";
        Class<?> input = loader.loadClass(quickstep + "InputConsumer");
        Class<?> utils = loader.loadClass(quickstep + "InputConsumerUtils");
        Class<?> deviceState = loader.loadClass(quickstep + "RecentsAnimationDeviceState");
        Class<?> gestureState = loader.loadClass(quickstep + "GestureState");
        Class<?> manager = loader.loadClass(taskbarPackage + "TaskbarManager");
        Class<?> monitor = loader.loadClass(system + "InputMonitorCompat");
        Class<?> overview = loader.loadClass(quickstep + "OverviewCommandHelper");
        Class<?> reset = loader.loadClass(quickstep + "inputconsumers.ResetGestureInputConsumer");
        Class<?> unstash = loader.loadClass(quickstep + "inputconsumers.TaskbarUnstashInputConsumer");
        Class<?> proxy = loader.loadClass(taskbarPackage + "TaskbarApiProxy");
        Constructor<?> createProxy = proxy.getConstructor(taskbarContext);
        Constructor<?> createUnstash = unstash.getConstructor(input, monitor, proxy,
                DisplayManager.class, overview, gestureState, int.class);
        Method select = utils.getMethod("newConsumer", Context.class, boolean.class,
                loader.loadClass(quickstep + "OverviewComponentObserver"), deviceState, gestureState,
                gestureState, loader.loadClass(quickstep + "TaskAnimationManager"), monitor,
                loader.loadClass(quickstep + "AbsSwipeUpHandler$Factory"), Consumer.class,
                loader.loadClass(system + "InputChannelCompat$InputEventReceiver"), manager,
                overview, MotionEvent.class, loader.loadClass(quickstep + "RotationTouchHelper"),
                loader.loadClass("com.android.wm.shell.shared.desktopmode.DesktopState"),
                loader.loadClass(LAUNCHER_PACKAGE + ".statehandlers.DesktopVisibilityController"));
        if (select.getReturnType() != input || !Modifier.isStatic(select.getModifiers())) {
            throw new NoSuchMethodException("InputConsumerUtils.newConsumer");
        }
        Method flags = instanceMethod(deviceState, "getSysuiStateFlags", long.class);
        Method gestural = instanceMethod(deviceState, "isFullyGesturalNavMode", boolean.class);
        Method gesturesAllowed = deviceState.getDeclaredMethod("canStartAnyGesture");
        gesturesAllowed.setAccessible(true);
        Method displayId = instanceMethod(gestureState, "getDisplayId", int.class);
        Method taskbarForDisplay = instanceMethod(manager, "getTaskbarForDisplay",
                taskbarContext, int.class);
        Method isInApp = instanceMethod(taskbarContext, "isInApp", boolean.class);
        Method isStashed = instanceMethod(taskbarContext, "isTaskbarStashed", boolean.class);
        Method isLauncherStashed = instanceMethod(
                taskbarContext, "isInStashedLauncherState", boolean.class);
        Method cleanup = instanceMethod(taskbarContext, "addInputConsumerToCleanUp", void.class, input);
        deferLandscapeReveal(loader, quickstep, unstash, reset, input, proxy, gestureState,
                taskbarContext, isInApp, installed);

        installed.add(hook(select).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
            Object original = chain.proceed();
            MotionEvent event = (MotionEvent) chain.getArg(13);
            Object gesture = chain.getArg(5);
            if (!reset.isInstance(original) || event.getActionMasked() != MotionEvent.ACTION_DOWN
                    || event.getToolType(0) != MotionEvent.TOOL_TYPE_FINGER
                    || (int) displayId.invoke(gesture) != Display.DEFAULT_DISPLAY) {
                return original;
            }
            Object context = taskbarForDisplay.invoke(chain.getArg(11), Display.DEFAULT_DISPLAY);
            if (!ownsTaskbar(context) || !Boolean.TRUE.equals(isInApp.invoke(context))) {
                return original;
            }
            if (!isLandscapeTaskbar(context)) {
                return original;
            }
            Object state = chain.getArg(3);
            if (((long) flags.invoke(state) & NAV_BAR_HIDDEN) == 0
                    || !Boolean.TRUE.equals(gestural.invoke(state))
                    || !Boolean.TRUE.equals(gesturesAllowed.invoke(state))
                    || !Boolean.TRUE.equals(isStashed.invoke(context))
                    || Boolean.TRUE.equals(isLauncherStashed.invoke(context))) {
                return original;
            }

            // Keep Quickstep's reset consumer as the delegate so this swipe has no Home or
            // Overview handler. Trebuchet still owns the reveal threshold and gesture lifetime.
            Context service = (Context) chain.getArg(0);
            Object consumer = createUnstash.newInstance(original, chain.getArg(7),
                    createProxy.newInstance(context), service.getSystemService(DisplayManager.class),
                    chain.getArg(12), gesture, ViewConfiguration.get(service).getScaledTouchSlop());
            cleanup.invoke(context, consumer);
            return consumer;
        }));
    }

    private void deferLandscapeReveal(ClassLoader loader, String quickstep, Class<?> unstash,
            Class<?> reset, Class<?> input, Class<?> proxy, Class<?> gestureState,
            Class<?> taskbarContext, Method isInApp, List<HookHandle> installed)
            throws ReflectiveOperationException {
        Class<?> delegateType = loader.loadClass(quickstep + "inputconsumers.DelegateInputConsumer");
        Class<?> endTarget = loader.loadClass(quickstep + "GestureState$GestureEndTarget");
        Field delegate = declaredInstanceField(delegateType, "mDelegate", input);
        Field api = declaredInstanceField(unstash, "mTaskbarApiProxy", proxy);
        Field gesture = declaredInstanceField(unstash, "mGestureState", gestureState);
        Field passed = declaredInstanceField(unstash, "mHasPassedTaskbarNavThreshold", boolean.class);
        Field context = publicInstanceField(proxy, "taskbarActivityContext", taskbarContext);
        Object lastTask = endTarget.getField("LAST_TASK").get(null);
        Method target = instanceMethod(gestureState, "getEndTarget", endTarget);
        Method setTarget = instanceMethod(gestureState, "setEndTarget", void.class,
                endTarget, boolean.class);
        Method animationRunning = instanceMethod(gestureState, "isRecentsAnimationRunning", boolean.class);
        Method motion = instanceMethod(unstash, "onMotionEvent", void.class, MotionEvent.class);
        Method reveal = instanceMethod(proxy, "onSwipeToUnstashTaskbar", void.class, boolean.class);
        requireDeoptimization(motion);

        ThreadLocal<Object> evaluatingSwipe = new ThreadLocal<>();
        Map<Object, Object> pending = Collections.synchronizedMap(new WeakHashMap<>());
        installed.add(hook(reveal).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
            if (evaluatingSwipe.get() == chain.getThisObject()) {
                return null;
            }
            return chain.proceed();
        }));
        installed.add(hook(setTarget).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
            Object result = chain.proceed();
            Object taskbar = pending.remove(chain.getThisObject());
            if (taskbar != null && chain.getArg(0) == lastTask) {
                Object activity = context.get(taskbar);
                if (isLandscapeTaskbar(activity) && Boolean.TRUE.equals(isInApp.invoke(activity))) {
                    reveal.invoke(taskbar, false);
                }
            }
            return result;
        }));
        installed.add(hook(motion).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
            MotionEvent event = (MotionEvent) chain.getArg(0);
            int action = event.getActionMasked();
            if ((action != MotionEvent.ACTION_MOVE && action != MotionEvent.ACTION_UP)
                    || event.getToolType(0) != MotionEvent.TOOL_TYPE_FINGER) {
                return chain.proceed();
            }
            Object consumer = chain.getThisObject();
            Object taskbar = api.get(consumer);
            if (taskbar == null || reset.isInstance(delegate.get(consumer))) {
                return chain.proceed();
            }
            Object activity = context.get(taskbar);
            if (!isLandscapeTaskbar(activity) || !Boolean.TRUE.equals(isInApp.invoke(activity))) {
                return chain.proceed();
            }
            if (action == MotionEvent.ACTION_MOVE) {
                // Keep the native threshold and let Quickstep choose the navigation destination.
                evaluatingSwipe.set(taskbar);
                try {
                    return chain.proceed();
                } finally {
                    evaluatingSwipe.remove();
                }
            }
            boolean crossedThreshold = passed.getBoolean(consumer);
            Object result = chain.proceed();
            if (crossedThreshold) {
                Object swipe = gesture.get(consumer);
                Object destination = target.invoke(swipe);
                if (destination == null && Boolean.TRUE.equals(animationRunning.invoke(swipe))) {
                    pending.put(swipe, taskbar);
                } else if (destination == null || destination == lastTask) {
                    reveal.invoke(taskbar, false);
                }
            }
            return result;
        }));
    }

    private boolean isLandscapeTaskbar(Object context) {
        if (!ownsTaskbar(context)) {
            return false;
        }
        Display display = ((Context) context).getDisplay();
        return display != null && (display.getRotation() == Surface.ROTATION_90
                || display.getRotation() == Surface.ROTATION_270);
    }

    private void stopSharedProfileUpdates(ClassLoader loader, String taskbarPackage,
            Class<?> profile, Class<?> taskbarContext, List<HookHandle> installed)
            throws ReflectiveOperationException {
        Class<?> baseUi = Class.forName(taskbarPackage + "TaskbarUIController", false, loader);
        Class<?> launcherUi = Class.forName(
                taskbarPackage + "LauncherTaskbarUIController", false, loader);
        Class<?> controllers = Class.forName(taskbarPackage + "TaskbarControllers", false, loader);
        Field group = publicInstanceField(baseUi, "mControllers", controllers);
        Field context = publicInstanceField(controllers, "taskbarActivityContext", taskbarContext);
        Method getProfile = instanceMethod(taskbarContext, "getDeviceProfile", profile);
        Method stashedChanged = instanceMethod(
                launcherUi, "onStashedInAppChanged", void.class, profile);
        installed.add(hook(stashedChanged).setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object taskbar = context.get(group.get(chain.getThisObject()));
                    return ownsTaskbar(taskbar)
                            ? chain.proceed(new Object[]{getProfile.invoke(taskbar)})
                            : chain.proceed();
                }));
    }

    private void installInsets(ClassLoader loader, String taskbarPackage, Class<?> stash,
            Field activity, Method pinned, boolean transparent, List<HookHandle> installed)
            throws ReflectiveOperationException {
        Class<?> controller = Class.forName(taskbarPackage + "TaskbarInsetsController", false, loader);
        Class<?> provider = Class.forName("android.view.InsetsFrameProvider", false, loader);
        Method setProvider = instanceMethod(controller, "setProviderInsets", void.class,
                provider, int.class, int.class);
        Class<?> providerArray = Array.newInstance(provider, 0).getClass();
        Method reuseProviders = instanceMethod(controller, "getProvidedInsets", providerArray,
                providerArray, int.class);
        Method refreshInsets = instanceMethod(
                controller, "onTaskbarOrBubblebarWindowHeightOrInsetsChanged", void.class);
        Class<?> contextType = activity.getType();
        Field insetContext = publicInstanceField(controller, "context", contextType);
        Field creatorField = provider.getField("CREATOR");
        if (!Modifier.isStatic(creatorField.getModifiers())
                || !Parcelable.Creator.class.isAssignableFrom(creatorField.getType())
                || !Parcelable.class.isAssignableFrom(provider)) {
            throw new NoSuchFieldException("InsetsFrameProvider.CREATOR");
        }
        Parcelable.Creator<?> creator = (Parcelable.Creator<?>) creatorField.get(null);
        requireDeoptimization(refreshInsets);
        requireDeoptimization(setProvider);
        installed.add(hook(reuseProviders).setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    if (!ownsTaskbar(insetContext.get(chain.getThisObject()))) {
                        return chain.proceed();
                    }
                    Object[] original = (Object[]) chain.getArg(0);
                    Object[] copy = original.clone();
                    // Cached display providers can also be referenced by the last submitted
                    // layout. Keep that snapshot intact so native copyFrom detects size changes.
                    Parcel parcel = Parcel.obtain();
                    try {
                        for (int i = 0; i < original.length; i++) {
                            parcel.setDataSize(0);
                            parcel.setDataPosition(0);
                            ((Parcelable) original[i]).writeToParcel(parcel, 0);
                            parcel.setDataPosition(0);
                            copy[i] = creator.createFromParcel(parcel);
                        }
                    } finally {
                        parcel.recycle();
                    }
                    return chain.proceed(new Object[]{copy, chain.getArg(1)});
                }));
        Method type = instanceMethod(provider, "getType", int.class);
        Method getSize = instanceMethod(provider, "getInsetsSize", Insets.class);
        Method setSize = instanceMethod(provider, "setInsetsSize", provider, Insets.class);
        Class<?> sizeOverride = loader.loadClass("android.view.InsetsFrameProvider$InsetsSizeOverride");
        Class<?> overrideArray = Array.newInstance(sizeOverride, 0).getClass();
        Method setOverrides = instanceMethod(provider, "setInsetsSizeOverrides", provider, overrideArray);
        Constructor<?> createOverride = sizeOverride.getConstructor(int.class, Insets.class);
        int[] appWindowTypes = {
            WindowManager.LayoutParams.TYPE_BASE_APPLICATION,
            WindowManager.LayoutParams.TYPE_APPLICATION,
            WindowManager.LayoutParams.TYPE_APPLICATION_STARTING
        };
        Object[] zeroOverrides = (Object[]) Array.newInstance(sizeOverride, appWindowTypes.length);
        for (int i = 0; i < appWindowTypes.length; i++) {
            zeroOverrides[i] = createOverride.newInstance(appWindowTypes[i], Insets.NONE);
        }
        Method forRotation = instanceMethod(
                controller, "getInsetsForGravityWithCutout", Insets.class, int.class, int.class, int.class);
        Class<?> resources = Class.forName(
                LAUNCHER_PACKAGE + ".testing.shared.ResourceUtils", false, loader);
        Method navigationSize = resources.getMethod(
                "getNavbarSize", String.class, android.content.res.Resources.class);
        installed.add(hook(setProvider).setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    Object controllerObject = chain.getThisObject();
                    Object context = insetContext.get(controllerObject);
                    Object source = chain.getArg(0);
                    if (!ownsTaskbar(context)) {
                        return result;
                    }
                    int sourceType = (int) type.invoke(source);
                    int rotation = (int) chain.getArg(2);
                    if (sourceType == WindowInsets.Type.navigationBars()) {
                        Insets nativeSize = (Insets) getSize.invoke(source);
                        boolean empty = Insets.NONE.equals(nativeSize);
                        if (empty && (rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270)) {
                            // An empty frame leaves the immersive navigation leash transparent.
                            setSize.invoke(source, forRotation.invoke(controllerObject,
                                    1, chain.getArg(1), rotation));
                        }
                        // WindowManager fixes the override types at window creation. Keep the
                        // same types across rotations and use Trebuchet's original app sizes.
                        Object[] overrides = zeroOverrides;
                        if (!empty) {
                            overrides = (Object[]) Array.newInstance(sizeOverride, appWindowTypes.length);
                            for (int i = 0; i < appWindowTypes.length; i++) {
                                overrides[i] = createOverride.newInstance(appWindowTypes[i], nativeSize);
                            }
                        }
                        setOverrides.invoke(source, (Object) overrides);
                    }
                    if (sourceType == WindowInsets.Type.mandatorySystemGestures()
                            && Boolean.TRUE.equals(pinned.invoke(context))) {
                        // Pinned mode normally ties this source to the app reservation, which
                        // can vanish on stash. Retain the phone's native gesture size.
                        int gestureHeight = (int) navigationSize.invoke(null,
                                "navigation_bar_gesture_height", ((Context) context).getResources());
                        setSize.invoke(source, forRotation.invoke(controllerObject,
                                gestureHeight, chain.getArg(1), chain.getArg(2)));
                    }
                    return result;
                }));
        if (!transparent) {
            return;
        }

        // A transparent pinned bar overlays content, like the native transient bar.
        // Retain the native stashed navigation height, including the gesture hint.
        Method contentHeight = instanceMethod(stash, "getContentHeightToReportToApps", int.class);
        Method tappableHeight = instanceMethod(stash, "getTappableHeightToReportToApps", int.class);
        Method stashedHeight = instanceMethod(stash, "getStashedHeight", int.class);
        Method stashed = instanceMethod(stash, "isStashed", boolean.class);
        Method inApp = instanceMethod(stash, "isInApp", boolean.class);
        requireDeoptimization(tappableHeight);
        installed.add(hook(contentHeight).setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object controllerObject = chain.getThisObject();
                    Object context = activity.get(controllerObject);
                    if (ownsTaskbar(context)
                            && Boolean.TRUE.equals(pinned.invoke(context))
                            && Boolean.TRUE.equals(inApp.invoke(controllerObject))
                            && Boolean.FALSE.equals(stashed.invoke(controllerObject))) {
                        return stashedHeight.invoke(controllerObject);
                    }
                    return chain.proceed();
                }));
    }

    private void installHomeStatusBar(ClassLoader loader, List<HookHandle> installed)
            throws ReflectiveOperationException {
        Class<?> launcher = Class.forName(LAUNCHER_PACKAGE + ".Launcher", false, loader);
        Class<?> state = Class.forName(LAUNCHER_PACKAGE + ".LauncherState", false, loader);
        Class<?> manager = Class.forName(LAUNCHER_PACKAGE + ".statemanager.StateManager", false, loader);
        Class<?> baseState = Class.forName(LAUNCHER_PACKAGE + ".statemanager.BaseState", false, loader);
        Object home = state.getField("NORMAL").get(null);
        Method managerFor = instanceMethod(launcher, "getStateManager", manager);
        Method currentState = instanceMethod(manager, "getState", baseState);
        Method windowFocus = instanceMethod(launcher, "onWindowFocusChanged", void.class, boolean.class);
        Method stateStart = instanceMethod(launcher, "onStateSetStart", void.class, state);
        Method stateEnd = instanceMethod(launcher, "onStateSetEnd", void.class, state);
        Method pause = instanceMethod(launcher, "onPause", void.class);
        Set<Activity> hiddenOnHome = Collections.newSetFromMap(new WeakHashMap<>());
        installed.add(hook(windowFocus).setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    Activity activity = (Activity) chain.getThisObject();
                    if (Boolean.TRUE.equals(chain.getArg(0))) {
                        updateHomeStatusBar(activity, hiddenOnHome,
                                currentState.invoke(managerFor.invoke(activity)) == home);
                    }
                    return result;
                }));
        installed.add(hook(stateStart).setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    if (chain.getArg(0) != home) {
                        updateHomeStatusBar((Activity) chain.getThisObject(), hiddenOnHome, false);
                    }
                    return result;
                }));
        installed.add(hook(stateEnd).setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    Activity activity = (Activity) chain.getThisObject();
                    if (chain.getArg(0) == home && activity.hasWindowFocus()) {
                        updateHomeStatusBar(activity, hiddenOnHome, true);
                    }
                    return result;
                }));
        installed.add(hook(pause).setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    updateHomeStatusBar((Activity) chain.getThisObject(), hiddenOnHome, false);
                    return chain.proceed();
                }));
    }

    private static void updateHomeStatusBar(Activity activity, Set<Activity> hiddenOnHome,
            boolean hide) {
        WindowInsetsController insets = activity.getWindow().getInsetsController();
        if (insets == null) {
            return;
        }
        if (hide && hiddenOnHome.add(activity)) {
            insets.hide(WindowInsets.Type.statusBars());
        } else if (!hide && hiddenOnHome.remove(activity)) {
            insets.show(WindowInsets.Type.statusBars());
        }
    }

    private void installIconCapacity(ClassLoader loader, String taskbarPackage, Class<?> taskbar,
            Class<?> profile, Class<?> properties, List<HookHandle> installed)
            throws ReflectiveOperationException {
        Class<?> view = Class.forName(taskbarPackage + "TaskbarView", false, loader);
        Class<?> callbacks = Class.forName(taskbarPackage + "TaskbarViewCallbacks", false, loader);
        Field contextField = publicInstanceField(view, "mActivityContext", taskbar);
        Field callbacksField = publicInstanceField(view, "mControllerCallbacks", callbacks);
        Field touchSize = publicInstanceField(view, "mIconTouchSize", int.class);
        Field margin = publicInstanceField(view, "mItemMarginLeftRight", int.class);
        margin.setAccessible(true);
        Field startAligned = publicInstanceField(view, "mShouldTryStartAlign", boolean.class);
        Class<?> container = Class.forName(taskbarPackage
                + "customization.containers.TaskbarPinnedAppIconContainer", false, loader);
        Field pinnedIcons = publicInstanceField(view, "mHotseatIconsContainer", container);
        Field pinnedIconMargin = publicInstanceField(container, "itemMarginLeftRight", int.class);
        Method getProfile = instanceMethod(taskbar, "getDeviceProfile", profile);
        Method deviceProperties = instanceMethod(profile, "getDeviceProperties", properties);
        Method width = instanceMethod(properties, "getWidthPx", int.class);
        Method layoutWidth = instanceMethod(view, "getIconLayoutWidth", int.class, int.class);
        Method bubbles = instanceMethod(callbacks, "getBubbleBarMaxCollapsedWidthIfVisible", float.class);
        Method maxIcons = instanceMethod(view, "calculateMaxNumIcons", int.class);
        int preferredSlots = DEFAULT_APP_SLOTS + TASKBAR_CONTROL_SLOTS;

        installed.add(hook(view.getDeclaredConstructor(Context.class, AttributeSet.class,
                        int.class, int.class)).setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    View bar = (View) chain.getThisObject();
                    Object context = contextField.get(bar);
                    if (!ownsTaskbar(context) || startAligned.getBoolean(bar)) {
                        return result;
                    }
                    Display display = ((Context) context).getDisplay();
                    int edge = taskbarEdgeClearance(display);
                    if (edge < 0) {
                        return result;
                    }
                    // Use the display's short side to keep native icon spacing consistent
                    // in both orientations. Retain the original touch size and artwork.
                    android.graphics.Point size = new android.graphics.Point();
                    display.getRealSize(size);
                    int shortSide = Math.min(size.x, size.y);
                    int spare = shortSide - 2 * edge - preferredSlots * touchSize.getInt(bar);
                    int originalMargin = margin.getInt(bar);
                    if (spare >= 0 && originalMargin > spare / (2 * preferredSlots)) {
                        int fittedMargin = spare / (2 * preferredSlots);
                        Object pinned = pinnedIcons.get(bar);
                        margin.setInt(bar, fittedMargin);
                        pinnedIconMargin.setInt(pinned, fittedMargin);
                    }
                    return result;
                }));
        requireDeoptimization(instanceMethod(view, "init", void.class, callbacks));
        requireDeoptimization(instanceMethod(view, "updateMaxNumIcons", boolean.class));
        installed.add(hook(maxIcons).setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    int nativeCapacity = (int) chain.proceed();
                    View bar = (View) chain.getThisObject();
                    Object context = contextField.get(bar);
                    if (!ownsTaskbar(context) || startAligned.getBoolean(bar)
                            || nativeCapacity >= preferredSlots) {
                        return nativeCapacity;
                    }
                    int edge = taskbarEdgeClearance(((Context) context).getDisplay());
                    if (edge < 0) {
                        return nativeCapacity;
                    }
                    Object events = callbacksField.get(bar);
                    edge += Math.max(0, (int) Math.ceil((float) bubbles.invoke(events)));
                    Object dimensions = deviceProperties.invoke(getProfile.invoke(context));
                    int available = (int) width.invoke(dimensions) - 2 * edge;
                    for (int slots = preferredSlots; slots > nativeCapacity; slots--) {
                        if ((int) layoutWidth.invoke(bar, slots) <= available) {
                            return slots;
                        }
                    }
                    return nativeCapacity;
                }));
    }

    private static int taskbarEdgeClearance(Display display) {
        if (display == null) {
            return -1;
        }
        DisplayCutout cutout = display.getCutout();
        if (cutout == null) {
            return 0;
        }
        if (!cutout.getBoundingRectBottom().isEmpty()) {
            return -1;
        }
        return Math.max(cutout.getSafeInsetLeft(), cutout.getSafeInsetRight());
    }

    private void installVisibility(ClassLoader loader, String taskbarPackage, Class<?> taskbar,
            Class<?> stash, Field stashActivity, Method transientMode, SharedPreferences preferences,
            List<HookHandle> installed) throws ReflectiveOperationException {
        Class<?> callbacks = Class.forName(taskbarPackage + "TaskbarViewCallbacks", false, loader);
        Class<?> divider = Class.forName(
                taskbarPackage + "customization.TaskbarDividerContainer", false, loader);
        Class<?> view = Class.forName(taskbarPackage + "TaskbarView", false, loader);
        Class<?> controllers = Class.forName(taskbarPackage + "TaskbarControllers", false, loader);
        Field callbackActivity = publicInstanceField(callbacks, "mActivity", taskbar);
        Field stashController = publicInstanceField(controllers, "taskbarStashController", stash);
        Method getControllers = instanceMethod(taskbar, "getControllers", controllers);
        Method inApp = instanceMethod(stash, "isInApp", boolean.class);
        Method hideTransient = instanceMethod(
                stash, "updateAndAnimateTransientTaskbar", void.class, boolean.class);
        Method hidePinned = instanceMethod(
                stash, "updateAndAnimatePinnedTaskbar", void.class, boolean.class);
        Method cancelTimeout = instanceMethod(stash, "cancelTimeoutIfExists", void.class);
        Method setCallbacks = instanceMethod(divider, "setUpCallbacks", void.class, callbacks);
        Method updateHandlers = view.getDeclaredMethod("updatePinningPopupEventHandlers");
        requireDeoptimization(updateHandlers);
        installed.add(hook(setCallbacks).setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object original = chain.proceed();
                    Object events = chain.getArg(0);
                    View dividerView = (View) chain.getThisObject();
                    if (events == null) {
                        dividerView.setOnClickListener(null);
                    } else {
                        Object context = callbackActivity.get(events);
                        if (ownsTaskbar(context)) {
                            dividerView.setOnClickListener(clicked -> {
                                try {
                                    Object stashing = stashController.get(getControllers.invoke(context));
                                    if (ownsTaskbar(context) && Boolean.TRUE.equals(inApp.invoke(stashing))) {
                                        Method hide = Boolean.TRUE.equals(transientMode.invoke(context))
                                                ? hideTransient : hidePinned;
                                        cancelTimeout.invoke(stashing);
                                        hide.invoke(stashing, true);
                                    }
                                } catch (ReflectiveOperationException | RuntimeException error) {
                                    log(Log.WARN, LOG_TAG, "Native taskbar hide failed: "
                                            + error.getClass().getSimpleName());
                                }
                            });
                        }
                    }
                    return original;
                }));

        Class<?> alarm = Class.forName(LAUNCHER_PACKAGE + ".Alarm", false, loader);
        Class<?> listener = Class.forName(taskbarPackage + "TaskbarStashController$1", false, loader);
        Class<?> alarmListener = Class.forName(
                taskbarPackage + "TaskbarStashController$$ExternalSyntheticLambda0", false, loader);
        Class<?> insets = Class.forName(taskbarPackage + "TaskbarInsetsController", false, loader);
        Class<?> drag = Class.forName(taskbarPackage + "TaskbarDragController", false, loader);
        Field dragController = publicInstanceField(controllers, "taskbarDragController", drag);
        Method dragging = instanceMethod(drag, "isDragging", boolean.class);
        Field listenerStash = publicInstanceField(listener, "this$0", stash);
        Field targetStashed = publicInstanceField(listener, "val$isStashed", boolean.class);
        Field timeoutAlarm = publicInstanceField(stash, "mTimeoutAlarm", alarm);
        Field stashControllers = publicInstanceField(stash, "mControllers", controllers);
        Field insetsController = publicInstanceField(controllers, "taskbarInsetsController", insets);
        Method refreshInsets = instanceMethod(
                insets, "onTaskbarOrBubblebarWindowHeightOrInsetsChanged", void.class);
        Method isStashed = instanceMethod(stash, "isStashed", boolean.class);
        Method stashedInApp = instanceMethod(stash, "isStashedInApp", boolean.class);
        Method schedule = instanceMethod(stash, "tryStartTaskbarTimeout", void.class);
        Method timeout = instanceMethod(stash, "getTaskbarAutoHideTimeout", long.class);
        Method onTimeout = instanceMethod(stash, "onTaskbarTimeout", void.class, alarm);
        Method pending = instanceMethod(alarm, "alarmPending", boolean.class);
        Method animationStart = instanceMethod(listener, "onAnimationStart", void.class, Animator.class);
        Method animationEnd = instanceMethod(listener, "onAnimationEnd", void.class, Animator.class);
        requireDeoptimization(schedule);
        requireDeoptimization(animationEnd);
        requireDeoptimization(stash.getDeclaredMethod("-$$Nest$mtryStartTaskbarTimeout", stash));
        requireDeoptimization(stash.getDeclaredMethod("lambda$init$1"));
        requireDeoptimization(instanceMethod(stash, "updateTaskbarTimeout", void.class, boolean.class));
        requireDeoptimization(instanceMethod(alarmListener, "onAlarm", void.class, alarm));
        Set<Object> landscapeTouches = Collections.newSetFromMap(new WeakHashMap<>());
        installLandscapeTouch(loader, taskbarPackage, taskbar, stashController, getControllers,
                inApp, isStashed, cancelTimeout, schedule, landscapeTouches, installed);

        // The end callback still clears Trebuchet's animator. Skip only its redundant
        // scheduling call when reveal or an interaction already armed the native alarm.
        ThreadLocal<Object> finishingReveal = new ThreadLocal<>();
        installed.add(hook(schedule).setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object controller = chain.getThisObject();
                    if (!ownsTaskbar(stashActivity.get(controller))) {
                        return chain.proceed();
                    }
                    if (!preferences.getBoolean(AUTO_HIDE, true)
                            || Boolean.FALSE.equals(inApp.invoke(controller))
                            || Boolean.TRUE.equals(stashedInApp.invoke(controller))
                            || landscapeTouches.contains(controller)
                            || Boolean.TRUE.equals(dragging.invoke(dragController.get(
                                    stashControllers.get(controller))))) {
                        cancelTimeout.invoke(controller);
                        return null;
                    }
                    Object nativeAlarm = timeoutAlarm.get(controller);
                    if (finishingReveal.get() == controller
                            && Boolean.TRUE.equals(pending.invoke(nativeAlarm))) {
                        return null;
                    }
                    return chain.proceed();
                }));
        installed.add(hook(timeout).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
            Object context = stashActivity.get(chain.getThisObject());
            if (!ownsTaskbar(context)) {
                return chain.proceed();
            }
            int requested = TaskbarPreferences.timeoutSeconds(preferences) * 1000;
            AccessibilityManager accessibility =
                    ((Context) context).getSystemService(AccessibilityManager.class);
            int effective = accessibility == null ? requested : accessibility.getRecommendedTimeoutMillis(
                    requested, AccessibilityManager.FLAG_CONTENT_CONTROLS);
            Log.d(LOG_TAG, "Taskbar timeout armed at uptime " + SystemClock.uptimeMillis()
                    + " ms (requested " + requested + " ms, effective " + effective + " ms)");
            return (long) effective;
        }));
        installed.add(hook(onTimeout).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
            Object controller = chain.getThisObject();
            if (ownsTaskbar(stashActivity.get(controller))
                    && (!preferences.getBoolean(AUTO_HIDE, true)
                            || landscapeTouches.contains(controller)
                            || Boolean.TRUE.equals(dragging.invoke(dragController.get(
                                    stashControllers.get(controller)))))) {
                return null;
            }
            return chain.proceed();
        }));
        installed.add(hook(animationStart).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
            Object result = chain.proceed();
            Object controller = listenerStash.get(chain.getThisObject());
            if (ownsTaskbar(stashActivity.get(controller))
                    && Boolean.TRUE.equals(inApp.invoke(controller))) {
                if (targetStashed.getBoolean(chain.getThisObject())) {
                    Log.d(LOG_TAG, "Taskbar hide animation started at uptime "
                            + SystemClock.uptimeMillis() + " ms");
                } else {
                    schedule.invoke(controller);
                }
            }
            return result;
        }));
        installed.add(hook(animationEnd).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
            Object controller = listenerStash.get(chain.getThisObject());
            if (!ownsTaskbar(stashActivity.get(controller))) {
                return chain.proceed();
            }
            boolean hiding = targetStashed.getBoolean(chain.getThisObject());
            Object previous = finishingReveal.get();
            if (!hiding) {
                finishingReveal.set(controller);
            }
            Object result;
            try {
                result = chain.proceed();
            } finally {
                if (previous == null) {
                    finishingReveal.remove();
                } else {
                    finishingReveal.set(previous);
                }
            }
            if (hiding && Boolean.TRUE.equals(isStashed.invoke(controller))) {
                // Pinned mode can report stashed height while the animation is running.
                // Publish the native steady-state insets after the animator is cleared.
                refreshInsets.invoke(insetsController.get(stashControllers.get(controller)));
                if (Boolean.TRUE.equals(inApp.invoke(controller))) {
                    Log.d(LOG_TAG, "Taskbar hide animation ended at uptime "
                            + SystemClock.uptimeMillis() + " ms");
                }
            }
            return result;
        }));

        Method dragStart = instanceMethod(taskbar, "onDragStart", void.class);
        Method dragEnd = instanceMethod(taskbar, "onDragEnd", void.class);
        installed.add(hook(dragStart).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
            Object result = chain.proceed();
            Object context = chain.getThisObject();
            if (ownsTaskbar(context)) {
                cancelTimeout.invoke(stashController.get(getControllers.invoke(context)));
            }
            return result;
        }));
        installed.add(hook(dragEnd).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
            Object result = chain.proceed();
            Object context = chain.getThisObject();
            if (ownsTaskbar(context)) {
                Object controller = stashController.get(getControllers.invoke(context));
                if (Boolean.FALSE.equals(pending.invoke(timeoutAlarm.get(controller)))) {
                    schedule.invoke(controller);
                }
            }
            return result;
        }));
    }

    private void installLandscapeTouch(ClassLoader loader, String taskbarPackage, Class<?> taskbar,
            Field stashController, Method getControllers, Method inApp, Method isStashed,
            Method cancelTimeout, Method schedule, Set<Object> landscapeTouches,
            List<HookHandle> installed) throws ReflectiveOperationException {
        Class<?> layer = loader.loadClass(taskbarPackage + "TaskbarDragLayer");
        Class<?> touch = loader.loadClass(taskbarPackage + "TaskbarStashViaTouchController");
        Field activity = publicInstanceField(touch, "activity", taskbar);
        Field threshold = publicInstanceField(touch, "gestureHeightYThreshold", float.class);
        Method getLayer = instanceMethod(taskbar, "getDragLayer", layer);
        Method bounds = instanceMethod(layer, "getLastDrawnTransientRect", RectF.class);
        Method dispatch = instanceMethod(layer, "dispatchTouchEvent", boolean.class, MotionEvent.class);
        Method intercept = instanceMethod(touch, "onControllerInterceptTouchEvent", boolean.class,
                MotionEvent.class);
        installed.add(hook(dispatch).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
            MotionEvent event = (MotionEvent) chain.getArg(0);
            int action = event.getActionMasked();
            if (action != MotionEvent.ACTION_DOWN && action != MotionEvent.ACTION_UP
                    && action != MotionEvent.ACTION_CANCEL) {
                return chain.proceed();
            }
            View dragLayer = (View) chain.getThisObject();
            Context context = dragLayer.getContext();
            if (action == MotionEvent.ACTION_DOWN ? !isLandscapeTaskbar(context) : !ownsTaskbar(context)) {
                return chain.proceed();
            }
            Object controller = stashController.get(getControllers.invoke(context));
            if (action == MotionEvent.ACTION_DOWN) {
                if (Boolean.TRUE.equals(inApp.invoke(controller))
                        && Boolean.FALSE.equals(isStashed.invoke(controller))) {
                    landscapeTouches.add(controller);
                    cancelTimeout.invoke(controller);
                }
                return chain.proceed();
            }
            try {
                return chain.proceed();
            } finally {
                if (landscapeTouches.remove(controller)) {
                    schedule.invoke(controller);
                }
            }
        }));
        installed.add(hook(intercept).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
            MotionEvent event = (MotionEvent) chain.getArg(0);
            Object controller = chain.getThisObject();
            Object context = activity.get(controller);
            if (event.getActionMasked() != MotionEvent.ACTION_DOWN || !isLandscapeTaskbar(context)) {
                return chain.proceed();
            }
            Object stash = stashController.get(getControllers.invoke(context));
            RectF drawnBounds = (RectF) bounds.invoke(getLayer.invoke(context));
            if (!landscapeTouches.contains(stash) || !drawnBounds.contains(event.getX(), event.getY())) {
                return chain.proceed();
            }
            // The native controller treats a background down above the gesture strip as
            // outside. Exempt the drawn bar while leaving native icon and swipe handling active.
            float stripTop = threshold.getFloat(controller);
            threshold.setFloat(controller, Math.min(stripTop, event.getRawY()));
            try {
                return chain.proceed();
            } finally {
                threshold.setFloat(controller, stripTop);
            }
        }));
    }

    private void installTransparency(ClassLoader loader, String taskbarPackage, Class<?> taskbar,
            List<HookHandle> installed) throws ReflectiveOperationException {
        Class<?> renderer = Class.forName(taskbarPackage + "TaskbarBackgroundRenderer", false, loader);
        Class<?> layer = Class.forName(taskbarPackage + "TaskbarDragLayer", false, loader);
        Field rendererContext = publicInstanceField(renderer, "context", taskbar);
        Field fill = publicInstanceField(renderer, "paint", Paint.class);
        Field stroke = publicInstanceField(renderer, "strokePaint", Paint.class);
        Method draw = instanceMethod(renderer, "draw", void.class, Canvas.class);
        Method dispatch = layer.getDeclaredMethod("dispatchDraw", Canvas.class);
        requireDeoptimization(dispatch);
        installed.add(hook(draw).setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object background = chain.getThisObject();
                    if (!ownsTaskbar(rendererContext.get(background))) {
                        return chain.proceed();
                    }
                    Paint fillPaint = (Paint) fill.get(background);
                    Paint strokePaint = (Paint) stroke.get(background);
                    int fillAlpha = fillPaint.getAlpha();
                    int strokeAlpha = strokePaint.getAlpha();
                    fillPaint.setAlpha(0);
                    strokePaint.setAlpha(0);
                    try {
                        // Let the renderer update geometry even when its pixels are transparent.
                        return chain.proceed();
                    } finally {
                        fillPaint.setAlpha(fillAlpha);
                        strokePaint.setAlpha(strokeAlpha);
                    }
                }));
    }

    private void installBubbleTap(ClassLoader loader, String taskbarPackage, Class<?> taskbar,
            Class<?> stash, SharedPreferences preferences) throws ReflectiveOperationException {
        Class<?> popup = Class.forName(taskbarPackage + "TaskbarPopupController", false, loader);
        Class<?> shortcut = Class.forName(LAUNCHER_PACKAGE + ".popup.SystemShortcut", false, loader);
        Class<?> factory = Class.forName(shortcut.getName() + "$Factory", false, loader);
        Class<?> activity = Class.forName(LAUNCHER_PACKAGE + ".views.ActivityContext", false, loader);
        Class<?> item = Class.forName(LAUNCHER_PACKAGE + ".model.data.ItemInfo", false, loader);
        Class<?> icon = Class.forName(LAUNCHER_PACKAGE + ".BubbleTextView", false, loader);
        Class<?> clickListener = Class.forName(
                taskbar.getName() + "$$ExternalSyntheticLambda0", false, loader);
        Class<?> controllers = Class.forName(taskbarPackage + "TaskbarControllers", false, loader);
        Class<?> systemUi = Class.forName("com.android.quickstep.SystemUiProxy", false, loader);
        Class<?> bubbles = Class.forName("com.android.wm.shell.bubbles.IBubbles", false, loader);
        Field bubbleEndpoint = systemUi.getDeclaredField("bubbles");
        if (bubbleEndpoint.getType() != bubbles || !IInterface.class.isAssignableFrom(bubbles)) {
            throw new NoSuchFieldException("SystemUiProxy.bubbles");
        }
        bubbleEndpoint.setAccessible(true);
        Field shortcutFactory = popup.getField("BUBBLE");
        if (shortcutFactory.getType() != factory || !Modifier.isStatic(shortcutFactory.getModifiers())) {
            throw new NoSuchFieldException("TaskbarPopupController.BUBBLE");
        }
        Object nativeFactory = shortcutFactory.get(null);
        Method createShortcut = instanceMethod(factory, "getShortcut", shortcut,
                activity, item, View.class);
        Field itemType = publicInstanceField(item, "itemType", int.class);
        Field user = publicInstanceField(item, "user", UserHandle.class);
        Method isDisabled = instanceMethod(item, "isDisabled", boolean.class);
        Method intent = instanceMethod(item, "getIntent", Intent.class);
        Method supportsBubbles = instanceMethod(taskbar, "areAppBubblesSupported", boolean.class);
        Method getControllers = instanceMethod(taskbar, "getControllers", controllers);
        Field stashController = publicInstanceField(controllers, "taskbarStashController", stash);
        Field proxy = publicInstanceField(stash, "mSystemUiProxy", systemUi);
        Method nativeClick = instanceMethod(taskbar, "onTaskbarIconClicked", void.class, View.class);
        Field resizeMode = ActivityInfo.class.getField("resizeMode");
        Method resizable = ActivityInfo.class.getMethod("isResizeableMode", int.class);
        requireDeoptimization(instanceMethod(clickListener, "onClick", void.class, View.class));

        hook(nativeClick).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(chain -> {
            Object context = chain.getThisObject();
            View view = (View) chain.getArg(0);
            if (!ownsTaskbar(context) || !preferences.getBoolean(BUBBLES_ON_TAP, false)
                    || !icon.isInstance(view)) {
                return chain.proceed();
            }
            Object entry = view.getTag();
            // App icons only. Leave folders, deep shortcuts, app pairs and recent tasks native.
            if (!item.isInstance(entry) || itemType.getInt(entry) != 0
                    || !Process.myUserHandle().equals(user.get(entry))
                    || Boolean.TRUE.equals(isDisabled.invoke(entry))
                    || Boolean.FALSE.equals(supportsBubbles.invoke(context))) {
                return chain.proceed();
            }
            Object stashing = stashController.get(getControllers.invoke(context));
            IInterface endpoint = (IInterface) bubbleEndpoint.get(proxy.get(stashing));
            Intent launch = (Intent) intent.invoke(entry);
            if (endpoint == null || !endpoint.asBinder().isBinderAlive() || launch == null) {
                return chain.proceed();
            }
            // The Shell request has no result. Use fullscreen when activity eligibility
            // cannot be confirmed locally, including apps in another user profile.
            PackageManager pm = ((Context) context).getPackageManager();
            ResolveInfo resolved = pm.resolveActivity(launch, PackageManager.MATCH_DEFAULT_ONLY);
            if (resolved == null || resolved.activityInfo == null || !resolved.activityInfo.enabled
                    || Boolean.FALSE.equals(resizable.invoke(null, resizeMode.getInt(resolved.activityInfo)))) {
                return chain.proceed();
            }
            Object nativeShortcut = createShortcut.invoke(nativeFactory, context, entry, view);
            if (!(nativeShortcut instanceof View.OnClickListener click)) {
                return chain.proceed();
            }
            click.onClick(view);
            return null;
        });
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

    private static Field declaredInstanceField(Class<?> owner, String name, Class<?> type)
            throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        if (field.getType() != type || Modifier.isStatic(field.getModifiers())) {
            throw new NoSuchFieldException(name);
        }
        field.setAccessible(true);
        return field;
    }
}
