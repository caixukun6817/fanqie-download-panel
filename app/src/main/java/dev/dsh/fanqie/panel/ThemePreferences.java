package dev.dsh.fanqie.panel;

import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Display preference only. Never reads host tasks, export locations or framework configuration. */
public final class ThemePreferences {
    public static final String MATERIAL = "material", MIUIX = "miuix";
    public static final Uri URI = Uri.parse("content://" + ExportProtocol.MODULE + ".theme/theme");
    static final String COLUMN = "mode";
    private static final String PREFS = "panel_appearance_v1", HOST_CACHE = "panel_appearance_cache_v1";
    private static final Object SAVE_LOCK = new Object();
    private static String confirmed; // Same-process provider publishes only the last confirmed commit.
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "PanelAppearance");
        thread.setDaemon(true);
        return thread;
    });
    private ThemePreferences() {}

    public interface Callback { void onTheme(String mode); }
    private static boolean valid(String value) { return MATERIAL.equals(value) || MIUIX.equals(value); }
    private static String normalized(String value) { return valid(value) ? value : MATERIAL; }

    /** Own-process preference; callers perform writes off the UI thread. */
    public static String get(Context context) {
        synchronized (SAVE_LOCK) {
            if (confirmed != null) return confirmed;
            try {
                confirmed = normalized(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(COLUMN, MATERIAL));
                return confirmed;
            } catch (RuntimeException error) {
                return MATERIAL;
            }
        }
    }

    public static boolean set(Context context, String value) {
        if (!valid(value) || !ExportProtocol.MODULE.equals(context.getPackageName())) return false;
        synchronized (SAVE_LOCK) {
            final String previous = get(context);
            try {
                if (!context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(COLUMN, value).commit()) {
                    // commit(false) may still change SharedPreferences' memory snapshot.
                    // Keep readers on previous and best-effort restore the persisted snapshot too.
                    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(COLUMN, previous).commit();
                    return false;
                }
                confirmed = value;
            } catch (RuntimeException error) {
                try { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(COLUMN, previous).commit(); }
                catch (RuntimeException ignored) { }
                return false;
            }
        }
        try { context.getContentResolver().notifyChange(URI, null, false); }
        catch (RuntimeException error) { ExportDiagnostics.event("theme_notify", "result=unavailable"); }
        return true;
    }

    /** One refresh on resume and event-driven refreshes thereafter. close() suppresses pending replies. */
    public static AutoCloseable observeHost(Context context, Callback callback) {
        Observer observer = new Observer(context.getApplicationContext(), callback);
        observer.start();
        return observer;
    }

    private static final class Observer implements AutoCloseable {
        private final Context context;
        private final ContentResolver resolver;
        private final AtomicBoolean closed = new AtomicBoolean();
        private final ContentObserver changes = new ContentObserver(MAIN) {
            @Override public void onChange(boolean selfChange) { request(); }
        };
        private Callback callback;
        private String last;
        private boolean registered, querying, dirty;

        Observer(Context context, Callback callback) {
            this.context = context;
            this.resolver = context.getContentResolver();
            this.callback = callback;
        }
        void start() {
            if (Looper.myLooper() != Looper.getMainLooper()) { MAIN.post(this::start); return; }
            if (closed.get()) return;
            try { resolver.registerContentObserver(URI, false, changes); registered = true; }
            catch (RuntimeException error) { ExportDiagnostics.event("theme_observer", "result=unavailable"); }
            request();
        }
        void request() {
            if (Looper.myLooper() != Looper.getMainLooper()) { MAIN.post(this::request); return; }
            if (closed.get()) return;
            if (querying) { dirty = true; return; }
            querying = true;
            IO.execute(() -> {
                if (closed.get()) { MAIN.post(() -> finish(null)); return; }
                String value = null;
                try (Cursor cursor = resolver.query(URI, new String[]{COLUMN}, null, null, null)) {
                    if (cursor != null && cursor.getCount() == 1 && cursor.moveToFirst()) {
                        int index = cursor.getColumnIndex(COLUMN);
                        if (index >= 0) {
                            String candidate = cursor.getString(index);
                            if (valid(candidate)) {
                                value = candidate;
                                context.getSharedPreferences(HOST_CACHE, Context.MODE_PRIVATE).edit().putString(COLUMN, candidate).apply();
                            }
                        }
                    }
                } catch (RuntimeException error) {
                    ExportDiagnostics.event("theme_query", "result=unavailable type=" + error.getClass().getSimpleName());
                }
                if (value == null) {
                    try { value = normalized(context.getSharedPreferences(HOST_CACHE, Context.MODE_PRIVATE).getString(COLUMN, MATERIAL)); }
                    catch (RuntimeException error) { value = MATERIAL; }
                }
                final String result = value;
                MAIN.post(() -> finish(result));
            });
        }
        void finish(String value) {
            querying = false;
            if (closed.get()) return;
            if (value != null && !value.equals(last)) {
                last = value;
                Callback target = callback;
                if (target != null) target.onTheme(value);
            }
            if (dirty) { dirty = false; request(); }
        }
        @Override public void close() {
            if (!closed.compareAndSet(false, true)) return;
            Runnable cleanup = () -> {
                callback = null;
                dirty = false;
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
