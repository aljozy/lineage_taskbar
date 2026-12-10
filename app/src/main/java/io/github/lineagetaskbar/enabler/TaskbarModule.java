// SPDX-License-Identifier: GPL-3.0-only
package io.github.lineagetaskbar.enabler;

import static io.github.lineagetaskbar.enabler.TaskbarPreferences.AUTO_HIDE;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.ENABLED;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.TRANSPARENT;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.GROUP;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.LAUNCHER_PACKAGE;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.LOG_TAG;
import static io.github.lineagetaskbar.enabler.TaskbarPreferences.TESTED_SDK;

import android.animation.Animator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Build;
import android.os.Parcel;
import android.os.Parcelable;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.View;
import android.view.accessibility.AccessibilityManager;

import java.lang.reflect.Array;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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
            installInsets(loader, taskbarPackage, stash, activity, transientMode, installed);
            installIconCapacity(loader, taskbarPackage, taskbarContext, profile, properties, installed);
            installVisibility(loader, taskbarPackage, taskbarContext, stash, activity,
                    transientMode, modulePreferences, installed);
            if (modulePreferences.getBoolean(TRANSPARENT, false)) {
                installTransparency(loader, taskbarPackage, taskbarContext, installed);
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
            Field activity, Method transientMode, List<HookHandle> installed)
            throws ReflectiveOperationException {
        Method contentHeight = instanceMethod(stash, "getContentHeightToReportToApps", int.class);
        Method touchableHeight = instanceMethod(stash, "getTouchableHeight", int.class);
        Method stashed = instanceMethod(stash, "isStashed", boolean.class);
        Method inApp = instanceMethod(stash, "isInApp", boolean.class);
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
        requireDeoptimization(setProvider);
        requireDeoptimization(refreshInsets);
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
        installed.add(hook(contentHeight).setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object original = chain.proceed();
                    Object controllerObject = chain.getThisObject();
                    Object context = activity.get(controllerObject);
                    if (!ownsTaskbar(context)) {
                        return original;
                    }
                    // Transient taskbar normally reports only the stashed height to apps.
                    if (Boolean.TRUE.equals(transientMode.invoke(context))
                            && Boolean.TRUE.equals(inApp.invoke(controllerObject))
                            && Boolean.FALSE.equals(stashed.invoke(controllerObject))) {
                        return Math.max((int) original, (int) touchableHeight.invoke(controllerObject));
                    }
                    return original;
                }));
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
        Field startAligned = publicInstanceField(view, "mShouldTryStartAlign", boolean.class);
        Method getProfile = instanceMethod(taskbar, "getDeviceProfile", profile);
        Method deviceProperties = instanceMethod(profile, "getDeviceProperties", properties);
        Method width = instanceMethod(properties, "getWidthPx", int.class);
        Method bubbles = instanceMethod(callbacks, "getBubbleBarMaxCollapsedWidthIfVisible", float.class);
        Method maxIcons = instanceMethod(view, "calculateMaxNumIcons", int.class);
        requireDeoptimization(instanceMethod(view, "init", void.class, callbacks));
        requireDeoptimization(instanceMethod(view, "updateMaxNumIcons", boolean.class));
        installed.add(hook(maxIcons).setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object original = chain.proceed();
                    View bar = (View) chain.getThisObject();
                    Object context = contextField.get(bar);
                    if (!ownsTaskbar(context) || startAligned.getBoolean(bar)) {
                        return original;
                    }
                    Display display = ((Context) context).getDisplay();
                    if (display == null) {
                        return original;
                    }
                    DisplayCutout cutout = display.getCutout();
                    if (cutout != null && !cutout.getBoundingRectBottom().isEmpty()) {
                        return original;
                    }
                    int edge = Math.round(8 * bar.getResources().getDisplayMetrics().density);
                    if (cutout != null) {
                        edge += Math.max(cutout.getSafeInsetLeft(), cutout.getSafeInsetRight());
                    }
                    edge += Math.max(0, (int) Math.ceil((float) bubbles.invoke(callbacksField.get(bar))));
                    Object dimensions = deviceProperties.invoke(getProfile.invoke(context));
                    int availableWidth = (int) width.invoke(dimensions) - 2 * edge;
                    int touch = touchSize.getInt(bar);
                    int cell = touch + 2 * Math.max(0, margin.getInt(bar));
                    if (cell <= 0) {
                        return original;
                    }
                    // Account for All Apps and the divider as complete native cells.
                    return Math.max((int) original, availableWidth / cell);
                }));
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
                            || Boolean.TRUE.equals(stashedInApp.invoke(controller))) {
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
                    && !preferences.getBoolean(AUTO_HIDE, true)) {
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
