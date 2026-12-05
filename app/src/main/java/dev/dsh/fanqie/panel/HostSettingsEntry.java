package dev.dsh.fanqie.panel;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.Toast;
import io.github.libxposed.api.XposedInterface;
import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Adds a real host settings item; independent of the reader and its feature switch. */
final class HostSettingsEntry {
    private static final String SETTINGS = "com.dragon.read.component.biz.impl.mine.settings.SettingsActivity";
    private static final String ROOT = "com.dragon.read.component.biz.impl.mine.settings.KmpRootSettingsActivity";
    private static final String ID = "dsh_fanqie_panel.module_options";
    private static final String GROUP = "root.dsh_module_options";
    private static final String TITLE = "模块选项";
    private static final Mapping[] MAPPINGS = {
        new Mapping(74532L, "kj6", "qh4", "ab6"),
        new Mapping(74732L, "sm6", "cj4", "he6")
    };
    private final XposedInterface framework;
    private final Map<Method, XposedInterface.HookHandle> handles = new LinkedHashMap<>();

    HostSettingsEntry(XposedInterface framework) { this.framework = framework; }

    /** Installation failures are isolated so a reader-hook failure cannot remove this entry. */
    synchronized void install(ClassLoader loader) {
        try {
            Class<?> settings = Class.forName(SETTINGS, false, loader);
            Class<?> adapter = Class.forName("com.dragon.read.recyler.c", false, loader);
            for (String name : new String[]{"k1", "l1"}) {
                try { installNative(settings.getDeclaredMethod(name, adapter), loader); }
                catch (Throwable error) { failure("install_native_" + name, error); }
            }
        } catch (Throwable error) { failure("install_native", error); }
        try {
            Class<?> root = Class.forName(ROOT, false, loader);
            Method create = root.getDeclaredMethod("onCreate", android.os.Bundle.class);
            if (!handles.containsKey(create)) {
                XposedInterface.HookHandle handle = framework.hook(create)
                        .setId("fanqie_module_options_root_create")
                        .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                        .intercept(chain -> {
                            try {
                                Object owner = chain.getThisObject();
                                if (owner instanceof Activity) {
                                    HostCompatibility.Profile profile = HostCompatibility.resolve((Activity) owner);
                                    Mapping selected = profile == null ? null : mapping(profile.versionCode);
                                    if (selected != null) installKmp(loader, selected);
                                }
                            } catch (Throwable error) { failure("install_kmp", error); }
                            return chain.proceed();
                        });
                handles.put(create, handle);
            }
        } catch (Throwable error) { failure("install_root", error); }
    }

    /** The attached root Activity supplies the exact version before its original onCreate builds the list. */
    private synchronized void installKmp(ClassLoader loader, Mapping mapping) throws ReflectiveOperationException {
        KmpBinding binding = new KmpBinding(loader, mapping);
        Method method = binding.provider.getDeclaredMethod("a");
        if (method.getReturnType() != List.class) throw new NoSuchMethodException("settings list");
        if (handles.containsKey(method)) return;
        XposedInterface.HookHandle handle = framework.hook(method)
                .setId("fanqie_module_options_kmp")
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    try { return binding.insert(chain.getThisObject(), result); }
                    catch (Throwable error) { failure("kmp_list", error); return result; }
                });
        handles.put(method, handle);
        framework.log(Log.INFO, "FanqiePanel", "event=settings_hook kind=kmp code=" + mapping.code + " result=ok");
    }

    private void installNative(Method method, ClassLoader loader) {
        if (handles.containsKey(method)) return;
        if (method.getReturnType() != List.class) throw new IllegalArgumentException("settings list");
        XposedInterface.HookHandle handle = framework.hook(method)
                .setId("fanqie_module_options_native_" + method.getName())
                .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT)
                .intercept(chain -> {
                    Object result = chain.proceed();
                    try {
                        Object owner = chain.getThisObject();
                        if (!(owner instanceof Activity)) return result;
                        Activity activity = (Activity) owner;
                        HostCompatibility.Profile profile = HostCompatibility.resolve(activity);
                        Mapping mapping = profile == null ? null : mapping(profile.versionCode);
                        if (mapping == null || activity.isFinishing() || activity.isDestroyed()) return result;
                        NativeBinding binding = new NativeBinding(loader, mapping);
                        List<?> original = checkedList(result, binding.itemType);
                        if (original == null) return result;
                        for (Object item : original) {
                            Object action = binding.click.get(item);
                            if (action != null && Proxy.isProxyClass(action.getClass())
                                    && Proxy.getInvocationHandler(action).getClass().getName().equals(FeatureClick.class.getName())) {
                                return result;
                            }
                        }
                        List<Object> items = new ArrayList<>(original.size() + 1);
                        items.add(binding.newItem(activity));
                        items.addAll(original);
                        ExportDiagnostics.event("host_settings", "kind=native result=entry_added");
                        return items;
                    } catch (Throwable error) { failure("native_list", error); return result; }
                });
        handles.put(method, handle);
        framework.log(Log.INFO, "FanqiePanel", "event=settings_hook kind=native method=" + method.getName() + " result=ok");
    }

    private static Mapping mapping(long code) {
        for (Mapping value : MAPPINGS) if (value.code == code) return value;
        return null;
    }

    private static List<?> checkedList(Object result, Class<?> itemType) {
        if (!(result instanceof List<?>)) return null;
        List<?> list = (List<?>) result;
        if (list.size() > 2000) return null;
        for (Object item : list) if (!itemType.isInstance(item)) return null;
        return list;
    }

    private void failure(String stage, Throwable error) {
        try {
            framework.log(Log.ERROR, "FanqiePanel", "event=settings_fallback stage=" + stage
                    + " type=" + error.getClass().getSimpleName());
        } catch (Throwable ignored) { /* Diagnostics cannot change the original host call. */ }
    }

    private static final class Mapping {
        final long code;
        final String nativePackage, providerPackage, modelPackage;
        Mapping(long code, String nativePackage, String providerPackage, String modelPackage) {
            this.code = code;
            this.nativePackage = nativePackage;
            this.providerPackage = providerPackage;
            this.modelPackage = modelPackage;
        }
    }

    private static class NativeBinding {
        final Class<?> itemType, clickType;
        final Constructor<?> itemConstructor;
        final Field title, click;
        NativeBinding(ClassLoader loader, Mapping mapping) throws ReflectiveOperationException {
            itemType = Class.forName(mapping.nativePackage + ".e", false, loader);
            clickType = Class.forName(mapping.nativePackage + ".a", false, loader);
            if (!clickType.isInterface()) throw new NoSuchMethodException("settings click interface");
            Method callback = clickType.getDeclaredMethod("a", View.class, itemType, int.class);
            if (callback.getReturnType() != void.class) throw new NoSuchMethodException("settings click result");
            itemConstructor = itemType.getConstructor();
            title = itemType.getField("e");
            click = itemType.getField("o");
            if (title.getType() != CharSequence.class || click.getType() != clickType)
                throw new NoSuchFieldException("settings item fields");
        }
        Object newItem(Activity activity) throws ReflectiveOperationException {
            Object item = itemConstructor.newInstance();
            title.set(item, TITLE);
            Object action = Proxy.newProxyInstance(clickType.getClassLoader(), new Class<?>[]{clickType}, new FeatureClick(activity));
            click.set(item, action);
            return item;
        }
    }

    private static final class KmpBinding extends NativeBinding {
        final Mapping mapping;
        final Class<?> provider, model;
        final Field activity, id;
        final Constructor<?> wrapperConstructor, actionConstructor;
        KmpBinding(ClassLoader loader, Mapping mapping) throws ReflectiveOperationException {
            super(loader, mapping);
            this.mapping = mapping;
            provider = Class.forName(mapping.providerPackage + ".h", false, loader);
            Class<?> wrapper = Class.forName(mapping.providerPackage + ".h$b", false, loader);
            Class<?> action = Class.forName(mapping.providerPackage + ".i", false, loader);
            model = Class.forName(mapping.modelPackage + ".c", false, loader);
            Class<?> root = Class.forName(ROOT, false, loader);
            activity = provider.getField("a");
            id = model.getField("a");
            if (activity.getType() != root || id.getType() != String.class || !model.isAssignableFrom(action))
                throw new NoSuchFieldException("root settings provider");
            wrapperConstructor = wrapper.getConstructor(itemType, String.class);
            actionConstructor = action.getConstructor(String.class, String.class, String.class, String.class,
                    wrapper, provider, int.class, String.class, String.class, boolean.class, boolean.class);
        }
        Object insert(Object owner, Object result) throws Exception {
            if (!provider.isInstance(owner)) return result;
            Object context = activity.get(owner);
            if (!(context instanceof Activity)) return result;
            Activity host = (Activity) context;
            HostCompatibility.Profile profile = HostCompatibility.resolve(host);
            if (profile == null || profile.versionCode != mapping.code || host.isFinishing() || host.isDestroyed()) return result;
            List<?> original = checkedList(result, model);
            if (original == null) return result;
            for (Object item : original) if (ID.equals(id.get(item))) return result;
            Object nativeItem = newItem(host);
            Object wrapped = wrapperConstructor.newInstance(nativeItem, GROUP);
            Object row = actionConstructor.newInstance(ID, TITLE, TITLE, "功能开关", wrapped, owner, 0, GROUP, null, false, true);
            List<Object> items = new ArrayList<>(original.size() + 1);
            items.add(row);
            items.addAll(original);
            ExportDiagnostics.event("host_settings", "kind=kmp result=entry_added");
            return items;
        }
    }

    /** Implements only the host's public click interface; preferences are still written by the module UID. */
    private static final class FeatureClick implements InvocationHandler {
        final WeakReference<Activity> owner;
        FeatureClick(Activity activity) { owner = new WeakReference<>(activity); }
        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            if (method.getDeclaringClass() == Object.class) {
                if ("toString".equals(method.getName())) return ID;
                if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                if ("equals".equals(method.getName())) return args != null && args.length == 1 && proxy == args[0];
            }
            if (!"a".equals(method.getName()) || args == null || args.length != 3) return null;
            Activity activity = null;
            Context context = args[0] instanceof View ? ((View) args[0]).getContext() : null;
            for (int depth = 0; depth < 10 && context != null; depth++) {
                if (context instanceof Activity) { activity = (Activity) context; break; }
                if (!(context instanceof ContextWrapper)) break;
                Context next = ((ContextWrapper) context).getBaseContext();
                if (next == context) break;
                context = next;
            }
            if (activity == null) activity = owner.get();
            if (activity == null || activity.isFinishing() || activity.isDestroyed()) return null;
            Activity target = activity;
            if (Looper.myLooper() == Looper.getMainLooper()) open(target);
            else target.runOnUiThread(() -> { if (!target.isFinishing() && !target.isDestroyed()) open(target); });
            return null;
        }
        private static void open(Activity activity) {
            try {
                Intent intent = new Intent().setComponent(new ComponentName("dev.dsh.fanqie.panel", "dev.dsh.fanqie.panel.MainActivity"));
                intent.putExtra("show_features", true);
                intent.putExtra("from_host_settings", true);
                activity.startActivity(intent);
            } catch (RuntimeException error) {
                ExportDiagnostics.event("host_settings", "result=open_failed type=" + error.getClass().getSimpleName());
                try { Toast.makeText(activity, "无法打开模块选项，请确认已安装新版番茄助手", Toast.LENGTH_LONG).show(); }
                catch (RuntimeException ignored) { /* The host may already be closing. */ }
            }
        }
    }
}
