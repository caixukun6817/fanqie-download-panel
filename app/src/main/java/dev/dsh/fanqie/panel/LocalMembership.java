package dev.dsh.fanqie.panel;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.util.Log;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Optional process-local overrides. No account writes, purchase callbacks or server responses. */
final class LocalMembership {
    private static final String MANAGER = "com.dragon.read.component.biz.impl.privilege.PrivilegeManager";
    private final XposedInterface framework;
    private final List<XposedInterface.HookHandle> handles = new ArrayList<>();
    private ClassLoader loader;
    private volatile Binding binding;
    private AutoCloseable observer;
    private long watchGeneration;
    private volatile boolean enabled, usable;

    LocalMembership(XposedInterface framework) { this.framework = framework; }

    synchronized void install(ClassLoader targetLoader) {
        if (loader == targetLoader) return;
        reset();
        List<XposedInterface.HookHandle> attempt = new ArrayList<>();
        try {
            Method create = Activity.class.getDeclaredMethod("onCreate", Bundle.class);
            Method resume = Activity.class.getDeclaredMethod("onResume");
            create.setAccessible(true);
            resume.setAccessible(true);
            attempt.add(framework.hook(create).setId("fanqie_membership_bootstrap_create")
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT).intercept(chain -> {
                        try { refresh(chain.getThisObject(), targetLoader, false); }
                        catch (Throwable error) { failure("bootstrap_create", error); }
                        return chain.proceed();
                    }));
            attempt.add(framework.hook(resume).setId("fanqie_membership_bootstrap_resume")
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT).intercept(chain -> {
                        Object original = chain.proceed();
                        try { refresh(chain.getThisObject(), targetLoader, true); }
                        catch (Throwable error) { failure("bootstrap_resume", error); }
                        return original;
                    }));
            handles.addAll(attempt);
            loader = targetLoader;
        } catch (Throwable error) {
            unhook(attempt);
            failure("install_bootstrap", error);
        }
    }

    // Bootstrap/configuration callbacks run on MAIN; intercepted predicates read only volatile state.
    private synchronized void refresh(Object owner, ClassLoader targetLoader, boolean foreground)
            throws Exception {
        if (loader != targetLoader || !(owner instanceof Activity)) return;
        Activity activity = (Activity) owner;
        if (activity.isFinishing() || activity.isDestroyed()
                || !ReaderBridge.TARGET.equals(activity.getPackageName())) return;
        if (binding == null) {
            HostCompatibility.Profile profile = HostCompatibility.resolve(activity);
            if (profile == null) return;
            Binding candidate = new Binding(targetLoader, profile.versionCode);
            List<XposedInterface.HookHandle> attempt = new ArrayList<>();
            try {
                for (int index = 0; index < candidate.methods.length; index++) {
                    final int kind = index;
                    Method method = candidate.methods[index];
                    method.setAccessible(true);
                    attempt.add(framework.hook(method).setId("fanqie_local_membership_" + index)
                            .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                            .intercept(chain -> intercept(candidate, kind, chain)));
                }
                handles.addAll(attempt);
                binding = candidate;
                usable = true;
                event("install result=ok code=" + profile.versionCode + " count=" + attempt.size());
            } catch (Throwable error) {
                unhook(attempt);
                failure("install_values", error);
                return;
            }
        }
        if (observer == null) startObserver(activity.getApplicationContext());
        else if (foreground) FeaturePreferences.refreshHost(observer);
    }

    private Object intercept(Binding selected, int kind, XposedInterface.Chain chain) throws Throwable {
        if (kind >= 3) {
            if (active(selected) && (kind != 3 || selected.values.selected(chain.getArg(0)))) return true;
            return chain.proceed();
        }
        Object original = chain.proceed(); // Original exceptions propagate; never call twice.
        if (!active(selected)) return original;
        try {
            long now = System.currentTimeMillis();
            Object value;
            if (kind == 0) value = selected.values.copy(original, selected.values.defaultType, now);
            else if (kind == 1) value = selected.values.copyAll(original, now);
            else value = selected.values.copy(original, chain.getArg(0), now);
            return active(selected) ? value : original;
        } catch (Throwable error) {
            // A model contract violation suspends ALL overrides; keep the original host result.
            usable = false;
            failure("copy_fallback", error);
            return original;
        }
    }

    private boolean active(Binding selected) {
        return binding == selected && enabled && usable
                && MembershipValues.beforeDeadline(System.currentTimeMillis());
    }

    private void startObserver(Context context) {
        stopObserver();
        final long generation = ++watchGeneration;
        observer = FeaturePreferences.observeHost(context, new FeaturePreferences.Callback() {
            @Override public void onFeatures(Map<String, Boolean> values) {
                if (generation != watchGeneration) return;
                boolean next = Boolean.TRUE.equals(values.get(FeaturePreferences.LOCAL_MEMBERSHIP));
                if (enabled != next) event("config result=" + (next ? "enabled" : "disabled"));
                enabled = next;
            }
            @Override public void onUnavailable() {
                if (generation != watchGeneration) return;
                enabled = false;
                event("config result=unavailable override=suspended");
            }
        });
    }

    private void stopObserver() {
        enabled = false;
        watchGeneration++;
        AutoCloseable previous = observer;
        observer = null;
        if (previous != null) {
            try { previous.close(); }
            catch (Exception error) { failure("close_observer", error); }
        }
    }

    private void reset() {
        stopObserver();
        usable = false;
        binding = null;
        loader = null;
        unhook(handles);
        handles.clear();
    }

    private static void unhook(List<XposedInterface.HookHandle> owned) {
        for (XposedInterface.HookHandle handle : owned) {
            try { handle.unhook(); } catch (Throwable ignored) { }
        }
    }

    private void event(String details) {
        try { framework.log(Log.INFO, "FanqiePanel", "event=local_membership " + details); }
        catch (Throwable ignored) { }
    }

    private void failure(String stage, Throwable error) {
        try { framework.log(Log.ERROR, "FanqiePanel", "event=local_membership_fallback stage="
                + stage + " type=" + error.getClass().getSimpleName()); }
        catch (Throwable ignored) { }
    }

    private static final class Binding {
        final MembershipValues values;
        final Method[] methods;
        Binding(ClassLoader loader, long code) throws ReflectiveOperationException {
            if (code != 74532L && code != 74732L) throw new IllegalArgumentException("membership version");
            values = new MembershipValues(loader);
            Class<?> manager = Class.forName(MANAGER, false, loader);
            methods = new Method[]{
                method(manager, "getVipInfo", values.modelType),
                method(manager, "getAllVipInfo", List.class),
                method(manager, "getVipInfo", values.modelType, values.subtypeType),
                method(manager, code == 74532L ? "b" : "c", boolean.class, values.subtypeType),
                method(manager, "isVip", boolean.class),
                method(manager, "isNoAd", boolean.class, String.class),
                method(manager, "hasNoAdPrivilege", boolean.class),
                method(manager, "hasNoAdFollAllScene", boolean.class),
                method(manager, "isAnyVip", boolean.class)
            };
        }
        private static Method method(Class<?> owner, String name, Class<?> result, Class<?>... args)
                throws NoSuchMethodException {
            Method method = owner.getDeclaredMethod(name, args);
            if (method.getReturnType() != result || Modifier.isStatic(method.getModifiers()))
                throw new NoSuchMethodException("membership method contract " + name);
            return method;
        }
    }
}
