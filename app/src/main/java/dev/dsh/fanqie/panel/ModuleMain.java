package dev.dsh.fanqie.panel;

import android.app.Activity;
import android.os.Build;
import android.util.Log;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Modern API 102 only. Chapter requests retain the host's original access results. */
public final class ModuleMain extends XposedModule {
    private String process;
    private boolean runtimeReady;
    private boolean directoryHooksInstalled;
    private ClassLoader installedLoader;
    private String runtimeInfo = "运行时尚未核验";
    private final List<XposedInterface.HookHandle> handles = new ArrayList<>();
    private final PanelController panels = new PanelController();
    private final HostSettingsEntry settingsEntry = new HostSettingsEntry(this);
    private final LocalMembership localMembership = new LocalMembership(this);

    @Override public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam p) {
        process = p.getProcessName();
        try {
            int api = getApiVersion();
            runtimeInfo = getFrameworkName() + " " + getFrameworkVersion()
                + " (" + getFrameworkVersionCode() + ") / API " + api
                + " / props=0x" + Long.toHexString(getFrameworkProperties());
            runtimeReady = api >= 102 && Build.VERSION.SDK_INT >= 29 && !p.isSystemServer();
            log(Log.INFO, "FanqiePanel", "event=module_loaded api=" + api
                + " framework=" + getFrameworkName() + " code=" + getFrameworkVersionCode()
                + " props=0x" + Long.toHexString(getFrameworkProperties())
                + " process=" + process + " ready=" + runtimeReady);
        } catch (Throwable e) {
            runtimeReady = false;
            log(Log.ERROR, "FanqiePanel", "event=runtime_unavailable type=" + e.getClass().getSimpleName());
        }
    }

    private void installDirectoryHooks() {
        List<XposedInterface.HookHandle> attempt = new ArrayList<>();
        try {
            for (String name : new String[]{"onCreate", "onNewIntent"}) {
                Method method = Activity.class.getDeclaredMethod(name,
                        "onCreate".equals(name) ? android.os.Bundle.class : android.content.Intent.class);
                method.setAccessible(true);
                attempt.add(hook(method).setId("fanqie_directory_" + name)
                        .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT).intercept(chain -> {
                            Object result = chain.proceed();
                            try {
                                Object owner = chain.getThisObject();
                                if (owner instanceof Activity) {
                                    Activity activity = (Activity) owner;
                                    Object value = "onCreate".equals(name) ? activity.getIntent() : chain.getArgs().get(0);
                                    if (value instanceof android.content.Intent)
                                        DirectorySync.receive(activity, (android.content.Intent) value);
                                }
                            } catch (Throwable e) {
                                log(Log.ERROR, "FanqiePanel", "event=directory_fallback type=" + e.getClass().getSimpleName());
                            }
                            return result;
                        }));
            }
            handles.addAll(attempt);directoryHooksInstalled = true;
            log(Log.INFO, "FanqiePanel", "event=directory_hooks result=ok count=2");
        } catch (Throwable e) {
            for (XposedInterface.HookHandle handle : attempt) try { handle.unhook(); } catch (Throwable ignored) { }
            log(Log.ERROR, "FanqiePanel", "event=directory_hooks result=failed type=" + e.getClass().getSimpleName());
        }
    }

    @Override public synchronized void onPackageReady(XposedModuleInterface.PackageReadyParam p) {
        if (!runtimeReady || !ReaderBridge.TARGET.equals(p.getPackageName())
                || !ReaderBridge.TARGET.equals(process)) return;
        if (!directoryHooksInstalled) installDirectoryHooks();
        settingsEntry.install(p.getClassLoader());
        localMembership.install(p.getClassLoader());
        if (installedLoader == p.getClassLoader()) return;
        List<XposedInterface.HookHandle> attempt = new ArrayList<>();
        try {
            Class<?> c = Class.forName(ReaderBridge.READER, false, p.getClassLoader());
            for (String name : new String[]{"onResume", "onPause", "onDestroy"}) {
                Method m = c.getDeclaredMethod(name);
                m.setAccessible(true);
                attempt.add(hook(m).setId("fanqie_panel_" + name)
                    .setExceptionMode(XposedInterface.ExceptionMode.DEFAULT).intercept(chain -> {
                        Object result = chain.proceed(); // exactly once; original exceptions propagate
                        try {
                            Object host = chain.getThisObject();
                            if (host instanceof Activity) {
                                Activity a = (Activity) host;
                                if ("onResume".equals(name)) panels.onResume(a, runtimeInfo);
                                else if ("onPause".equals(name)) panels.onPause(a);
                                else panels.onDestroy(a);
                            }
                        } catch (Throwable e) {
                            log(Log.ERROR, "FanqiePanel", "event=panel_fallback hook=" + name
                                + " type=" + e.getClass().getSimpleName());
                        }
                        return result;
                    }));
            }
            handles.addAll(attempt);
            installedLoader = p.getClassLoader();
            log(Log.INFO, "FanqiePanel", "event=install_hook result=ok activity=ReaderActivity count=3");
        } catch (Throwable e) {
            for (XposedInterface.HookHandle h : attempt) {
                try { h.unhook(); } catch (Throwable ignored) { }
            }
            log(Log.ERROR, "FanqiePanel", "event=install_hook result=failed type=" + e.getClass().getSimpleName());
        }
    }
}
