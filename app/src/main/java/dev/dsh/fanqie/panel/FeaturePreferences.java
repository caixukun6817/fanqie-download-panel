package dev.dsh.fanqie.panel;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Registered feature switches only. Never exposes a file, task, directory or authorization. */
public final class FeaturePreferences {
    public static final String DOWNLOAD_PANEL = "download_panel";
    public static final String LOCAL_MEMBERSHIP = "local_membership";
    public static final Uri URI = Uri.parse("content://" + ExportProtocol.MODULE + ".features/features");
    static final String KEY = "key", ENABLED = "enabled";
    private static final String PREFS = "panel_features_v1";
    private static final Object SAVE_LOCK = new Object();
    private static Map<String, Boolean> confirmed;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final long[] RETRY_DELAYS_MS = {500L, 1500L, 4000L, 8000L};
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "PanelFeatures");
        thread.setDaemon(true);
        return thread;
    });

    public static final class Feature {
        public final String key, title, description;
        public final boolean defaultEnabled;
        private Feature(String key, String title, String description, boolean defaultEnabled) {
            this.key = key;
            this.title = title;
            this.description = description;
            this.defaultEnabled = defaultEnabled;
        }
    }

    // New features default OFF; only an explicit saved choice enables them.
    // The settings page and host observer both use this same registry.
    private static final List<Feature> FEATURES = Collections.unmodifiableList(java.util.Arrays.asList(
            new Feature(DOWNLOAD_PANEL, "阅读页下载面板",
                    "未设置时默认关闭，手动选择在覆盖升级后保留。开启后尝试在阅读页显示下载入口；配置暂时不可读时先暂停，再有限重试恢复。关闭后隐藏入口并暂停章节队列，不删除已有任务、缓存或已导出的 TXT。模块升级后重新启动番茄加载新版；开关表示已保存配置，不代表模块已注入。", false),
            new Feature(LOCAL_MEMBERSHIP, "本地会员",
                    "默认关闭。开启后在已适配的番茄版本中，将免广告 VIP、出版 VIP、SVIP 的本地状态和到期时间覆盖至 2099 年 12 月 31 日，并适配本地免广告判断。只修改读取结果，不改账号存档、支付或服务端权益；不保证覆盖所有广告。关闭或配置不可读时恢复原始读取，页面可能需重新进入。覆盖升级保留已保存选择；安装新版模块后重新启动番茄。", false)));

    private FeaturePreferences() {}
    public interface Callback {
        void onFeatures(Map<String, Boolean> values);
        default void onUnavailable() {}
    }
    public static List<Feature> all() { return FEATURES; }

    private static Feature requireFeature(String key) {
        for (Feature feature : FEATURES) if (feature.key.equals(key)) return feature;
        throw new IllegalArgumentException("Unknown feature");
    }

    private static Map<String, Boolean> read(Context context, String name) {
        SharedPreferences preferences = context.getSharedPreferences(name, Context.MODE_PRIVATE);
        Map<String, Boolean> values = new LinkedHashMap<>();
        for (Feature feature : FEATURES) {
            // Only a missing key uses the default; malformed saved data is a read failure.
            boolean value = preferences.getBoolean(feature.key, feature.defaultEnabled);
            values.put(feature.key, value);
        }
        return Collections.unmodifiableMap(values);
    }

    public static Map<String, Boolean> snapshot(Context context) {
        synchronized (SAVE_LOCK) {
            if (confirmed == null) confirmed = read(context, PREFS);
            return confirmed;
        }
    }

    public static boolean get(Context context, String key) {
        requireFeature(key);
        return Boolean.TRUE.equals(snapshot(context).get(key));
    }

    /** Called by the module's serial settings executor, never by an exported write endpoint. */
    public static boolean set(Context context, String key, boolean enabled) {
        requireFeature(key);
        if (!ExportProtocol.MODULE.equals(context.getPackageName())) return false;
        synchronized (SAVE_LOCK) {
            Map<String, Boolean> previous = snapshot(context);
            if (Boolean.valueOf(enabled).equals(previous.get(key))) return true;
            SharedPreferences preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            Boolean storedPrevious = preferences.contains(key) ? previous.get(key) : null;
            try {
                if (!preferences.edit().putBoolean(key, enabled).commit()) {
                    restore(preferences, key, storedPrevious);
                    return false;
                }
            } catch (RuntimeException error) {
                restore(preferences, key, storedPrevious);
                return false;
            }
            Map<String, Boolean> next = new LinkedHashMap<>(previous);
            next.put(key, enabled);
            confirmed = Collections.unmodifiableMap(next);
        }
        // Durable choices survive a temporarily unavailable notification channel.
        notifyFeatures(context.getApplicationContext());
        return true;
    }

    private static void restore(SharedPreferences preferences, String key, Boolean previous) {
        try {
            SharedPreferences.Editor editor = preferences.edit();
            if (previous == null) editor.remove(key); else editor.putBoolean(key, previous);
            editor.commit();
        } catch (RuntimeException ignored) { }
    }

    // MAIN owns this coalesced notifier; retries carry only URI invalidation, never old values.
    private static Notifier notification;
    private static void notifyFeatures(Context context) {
        MAIN.post(() -> {
            if (notification != null) MAIN.removeCallbacks(notification);
            notification = new Notifier(context.getContentResolver());
            notification.run();
        });
    }

    private static final class Notifier implements Runnable {
        private final ContentResolver resolver;
        private int attempt;
        Notifier(ContentResolver resolver) { this.resolver = resolver; }
        @Override public void run() {
            if (notification != this) return;
            IO.execute(() -> {
                boolean delivered = false;
                try { resolver.notifyChange(URI, null, 0); delivered = true; }
                catch (RuntimeException error) {
                    ExportDiagnostics.event("feature_notify", "result=unavailable saved=true");
                }
                final boolean success = delivered;
                MAIN.post(() -> {
                    if (notification != this) return;
                    if (success || attempt == RETRY_DELAYS_MS.length) {
                        notification = null;
                    } else {
                        MAIN.postDelayed(this, RETRY_DELAYS_MS[attempt++]);
                    }
                });
            });
        }
    }

    /** Read on resume/notification, with bounded recovery. close() cancels retries and replies. */
    public static AutoCloseable observeHost(Context context, Callback callback) {
        Observer observer = new Observer(context.getApplicationContext(), callback);
        observer.start();
        return observer;
    }

    /** Refresh a live subscription on foreground without discarding its last readable state. */
    public static void refreshHost(AutoCloseable subscription) {
        if (subscription instanceof Observer) ((Observer) subscription).refresh();
    }

    private static final class Observer implements AutoCloseable {
        private final ContentResolver resolver;
        private final AtomicBoolean closed = new AtomicBoolean();
        private final ContentObserver changes = new ContentObserver(MAIN) {
            @Override public void onChange(boolean selfChange) {
                retryAttempt = 0;
                request();
            }
        };
        private final Runnable retry = this::request;
        private Callback callback;
        private Map<String, Boolean> last;
        private boolean registered, querying, dirty, unavailable;
        private int retryAttempt;

        Observer(Context context, Callback callback) {
            this.resolver = context.getContentResolver();
            this.callback = callback;
        }
        void start() {
            if (Looper.myLooper() != Looper.getMainLooper()) { MAIN.post(this::start); return; }
            if (closed.get()) return;
            request();
        }
        void refresh() {
            if (Looper.myLooper() != Looper.getMainLooper()) { MAIN.post(this::refresh); return; }
            if (closed.get()) return;
            retryAttempt = 0;
            request();
        }
        void request() {
            if (Looper.myLooper() != Looper.getMainLooper()) { MAIN.post(this::request); return; }
            if (closed.get()) return;
            MAIN.removeCallbacks(retry);
            if (querying) { dirty = true; return; }
            if (!registered) {
                try { resolver.registerContentObserver(URI, false, changes); registered = true; }
                catch (RuntimeException error) {
                    ExportDiagnostics.event("feature_observer", "result=unavailable");
                    finish(null);
                    return;
                }
            }
            querying = true;
            IO.execute(() -> {
                Map<String, Boolean> result = null;
                if (!closed.get()) {
                    try (Cursor cursor = resolver.query(URI, new String[]{KEY, ENABLED}, null, null, null)) {
                        if (cursor == null || cursor.getCount() != FEATURES.size())
                            throw new IllegalStateException("Incomplete features");
                        int keyColumn = cursor.getColumnIndexOrThrow(KEY);
                        int enabledColumn = cursor.getColumnIndexOrThrow(ENABLED);
                        Map<String, Boolean> values = new LinkedHashMap<>();
                        while (cursor.moveToNext()) {
                            String key = cursor.getString(keyColumn);
                            requireFeature(key);
                            int value = cursor.getInt(enabledColumn);
                            if (cursor.isNull(enabledColumn) || (value != 0 && value != 1) || values.containsKey(key))
                                throw new IllegalStateException("Invalid feature value");
                            values.put(key, value == 1);
                        }
                        result = Collections.unmodifiableMap(values);
                    } catch (RuntimeException error) {
                        ExportDiagnostics.event("feature_query", "result=unavailable type=" + error.getClass().getSimpleName());
                    }
                }
                final Map<String, Boolean> values = result;
                MAIN.post(() -> finish(values));
            });
        }
        void finish(Map<String, Boolean> values) {
            querying = false;
            if (closed.get()) return;
            // A change arrived during I/O: never publish the now-obsolete result.
            if (dirty) { dirty = false; request(); return; }
            Callback target = callback;
            if (registered && values != null) {
                boolean changed = unavailable || !values.equals(last);
                unavailable = false;
                retryAttempt = 0;
                MAIN.removeCallbacks(retry);
                last = values;
                if (changed && target != null) target.onFeatures(values);
            } else {
                // Unknown is not a saved OFF choice. Suspend execution, then read afresh.
                if (!unavailable) {
                    unavailable = true;
                    if (target != null) target.onUnavailable();
                }
                if (retryAttempt < RETRY_DELAYS_MS.length) {
                    MAIN.postDelayed(retry, RETRY_DELAYS_MS[retryAttempt++]);
                }
            }
        }
        @Override public void close() {
            if (!closed.compareAndSet(false, true)) return;
            Runnable cleanup = () -> {
                callback = null;
                dirty = false;
                MAIN.removeCallbacks(retry);
                if (registered) {
                    registered = false;
                    try { resolver.unregisterContentObserver(changes); }
                    catch (RuntimeException ignored) { }
                }
            };
            if (Looper.myLooper() == Looper.getMainLooper()) cleanup.run(); else MAIN.post(cleanup);
        }
    }
}
