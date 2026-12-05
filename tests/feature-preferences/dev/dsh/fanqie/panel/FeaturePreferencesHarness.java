package dev.dsh.fanqie.panel;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/** Runs the unmodified production FeaturePreferences, with no Android or LSPosed runtime. */
public final class FeaturePreferencesHarness {
    private static final String KEY = "download_panel";
    // A literal key keeps this harness compilable against pre-membership source archives.
    private static final String MEMBERSHIP_KEY = "local_membership";
    private static final String PREFS = "panel_features_v1";
    private static final List<Long> EXPECTED_DELAYS = Arrays.asList(500L, 1500L, 4000L, 8000L);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static int passed, failed;

    @FunctionalInterface private interface Scenario { void run(Env env) throws Exception; }

    public static void main(String[] args) throws Exception {
        boolean unavailableApi;
        try { FeaturePreferences.Callback.class.getMethod("onUnavailable"); unavailableApi = true; }
        catch (NoSuchMethodException expected) { unavailableApi = false; }
        System.out.println("META\tonUnavailableApi\t" + unavailableApi);
        Method refreshApi = findRefreshApi();
        System.out.println("META\trefreshHostApi\t" + (refreshApi != null));
        for (FeaturePreferences.Feature feature : FeaturePreferences.all()) {
            System.out.println("FEATURE\t" + feature.key + "\t" + feature.defaultEnabled);
        }
        try {
            run("missing_defaults_false", env -> {
                expect(!FeaturePreferences.get(env, KEY), "missing key must default OFF");
                expect(!env.prefs().contains(KEY), "a default read must not write a choice");
            });
            run("explicit_true_survives_confirmed_recreation", env -> {
                expect(FeaturePreferences.set(env, KEY, true), "save true rejected");
                settle();
                env.prefs().reloadFromDisk();
                resetField("confirmed", null, true);
                expect(FeaturePreferences.get(env, KEY), "saved true was not restored");
                expect(env.prefs().diskValue(KEY).equals(Boolean.TRUE), "true was not in fixture durable store");
            });
            run("explicit_false_survives_confirmed_recreation", env -> {
                env.store(true);
                expect(FeaturePreferences.get(env, KEY), "initial true missing");
                expect(FeaturePreferences.set(env, KEY, false), "save false rejected");
                settle();
                env.prefs().reloadFromDisk();
                resetField("confirmed", null, true);
                expect(!FeaturePreferences.get(env, KEY), "saved false was not restored");
                expect(Boolean.FALSE.equals(env.prefs().diskValue(KEY)), "explicit false disappeared");
            });
            run("bad_type_is_error_without_cached_false", env -> {
                env.store("not-a-boolean");
                boolean threw = false;
                try { FeaturePreferences.snapshot(env); }
                catch (ClassCastException expected) { threw = true; }
                expect(threw, "malformed saved key was silently published as a default");
                env.store(true);
                expect(FeaturePreferences.get(env, KEY), "failed read poisoned confirmed with false");
            });
            run("failed_commit_restores_missing_key", env -> {
                env.prefs().failCommits.set(1);
                expect(!FeaturePreferences.set(env, KEY, true), "failed commit reported success");
                expect(!FeaturePreferences.get(env, KEY), "failed commit changed confirmed");
                expect(!env.prefs().contains(KEY), "rollback created a choice for a previously absent key");
                expect(env.prefs().diskValue(KEY) == null, "rollback persisted a spurious value");
            });
            run("notify_failure_keeps_committed_true", env -> {
                env.resolver.failNotifications.set(Integer.MAX_VALUE);
                boolean accepted = FeaturePreferences.set(env, KEY, true);
                settle();
                expect(accepted && Boolean.TRUE.equals(env.prefs().diskValue(KEY))
                        && FeaturePreferences.get(env, KEY),
                        "notify failure undid a durable save: accepted=" + accepted
                                + " disk=" + env.prefs().diskValue(KEY));
            });
            run("notifier_coalesces_without_replaying_old_true", env -> {
                env.resolver.failNotifications.set(1);
                boolean first = FeaturePreferences.set(env, KEY, true);
                settle();
                boolean second = FeaturePreferences.set(env, KEY, false);
                settle();
                drainRetries();
                expect(first && second, "durable saves must not depend on notification delivery");
                expect(env.resolver.notifications.get() == 2, "stale notification retry was not coalesced");
                expect(env.resolver.deliveredValues.equals(Collections.singletonList(false)),
                        "notification replayed an obsolete value: " + env.resolver.deliveredValues);
                expect(Boolean.FALSE.equals(env.prefs().diskValue(KEY)), "obsolete notifier overwrote false");
                expect(Handler.delayedCount() == 0, "successful notification retained a retry");
            });
            run("notification_budget_initial_plus_four", env -> {
                env.resolver.failNotifications.set(Integer.MAX_VALUE);
                FeaturePreferences.set(env, KEY, true);
                settle();
                drainRetries();
                expect(env.resolver.notifications.get() == 5,
                        "notification attempts=" + env.resolver.notifications.get() + ", expected 5");
                expect(Handler.scheduledDelays().equals(EXPECTED_DELAYS),
                        "notification delay budget=" + Handler.scheduledDelays());
                expect(Handler.delayedCount() == 0, "notification retry budget did not end");
                expect(Boolean.TRUE.equals(env.prefs().diskValue(KEY)), "retry exhaustion changed choice");
            });
            run("query_failure_then_retry_restores_true", env -> {
                env.store(true);
                env.resolver.failQueries.set(1);
                Recorder recorder = env.watch();
                settle();
                boolean suspendedWithoutFalse = recorder.unavailable == 1 && recorder.values.isEmpty();
                drainRetries();
                expect(suspendedWithoutFalse && recorder.values.equals(Collections.singletonList(true))
                                && env.resolver.queries.get() == 2,
                        "one query failure did not recover correctly: " + recorder
                                + " queries=" + env.resolver.queries.get());
                expect(Boolean.TRUE.equals(env.prefs().diskValue(KEY)), "query error modified durable true");
            });
            run("registration_failure_waits_for_monitor_then_fresh_read", env -> {
                env.store(true); // Provider fixture is ready to return true throughout this scenario.
                env.resolver.failRegistrations.set(1);
                Recorder recorder = env.watch();
                settle();
                boolean notEnabledWithoutMonitor = recorder.values.isEmpty() && recorder.unavailable == 1;
                int initialQueries = env.resolver.queries.get();
                drainRetries();
                // A failed registration need not query at all. Require a NEW read after monitoring recovers.
                expect(notEnabledWithoutMonitor && initialQueries <= 1
                                && env.resolver.registrations.get() == 2
                                && env.resolver.queries.get() == initialQueries + 1
                                && recorder.values.equals(Collections.singletonList(true)),
                        "registration recovery/fresh-read mismatch: " + recorder
                                + " initialQueries=" + initialQueries
                                + " registrations=" + env.resolver.registrations.get()
                                + " queries=" + env.resolver.queries.get());
            });
            run("query_budget_initial_plus_four_without_fake_off", env -> {
                env.store(true);
                env.resolver.failQueries.set(Integer.MAX_VALUE);
                Recorder recorder = env.watch();
                settle();
                drainRetries();
                expect(env.resolver.queries.get() == 5 && recorder.unavailable == 1
                                && recorder.values.isEmpty() && Handler.delayedCount() == 0,
                        "query failure budget/events mismatch: " + recorder
                                + " queries=" + env.resolver.queries.get());
                expect(Handler.scheduledDelays().equals(EXPECTED_DELAYS),
                        "query delay budget=" + Handler.scheduledDelays());
                expect(Boolean.TRUE.equals(env.prefs().diskValue(KEY)), "unavailable erased the saved choice");
            });
            run("registration_budget_initial_plus_four", env -> {
                env.store(true);
                env.resolver.failRegistrations.set(Integer.MAX_VALUE);
                Recorder recorder = env.watch();
                settle();
                drainRetries();
                expect(env.resolver.registrations.get() == 5 && env.resolver.queries.get() <= 5
                                && recorder.unavailable == 1 && recorder.values.isEmpty()
                                && Handler.delayedCount() == 0,
                        "registration retries enabled without monitoring or exceeded budget: " + recorder
                                + " registrations=" + env.resolver.registrations.get()
                                + " queries=" + env.resolver.queries.get());
            });
            run("authoritative_false_after_unavailable_ends_retries", env -> {
                env.store(false);
                env.resolver.failQueries.set(1);
                Recorder recorder = env.watch();
                settle();
                drainRetries();
                expect(recorder.unavailable == 1 && recorder.values.equals(Collections.singletonList(false))
                                && env.resolver.queries.get() == 2 && Handler.delayedCount() == 0,
                        "equal false swallowed recovery: " + recorder
                                + " queries=" + env.resolver.queries.get());
            });
            run("off_notification_discards_inflight_true", env -> {
                env.store(true);
                Gate gate = env.resolver.blockNextQuery();
                Recorder recorder = env.watch();
                gate.awaitStarted();
                env.store(false);
                env.resolver.emitChange();
                Handler.runReady();
                gate.release.countDown();
                settle();
                expect(recorder.values.equals(Collections.singletonList(false))
                                && env.resolver.queries.get() == 2,
                        "obsolete true was published after OFF notification: " + recorder);
            });
            run("close_suppresses_inflight_reply", env -> {
                env.store(true);
                Gate gate = env.resolver.blockNextQuery();
                Recorder recorder = env.watch();
                gate.awaitStarted();
                env.closeObserver(0);
                gate.release.countDown();
                settle();
                expect(recorder.values.isEmpty() && recorder.unavailable == 0,
                        "closed observer received a late reply: " + recorder);
                expect(env.resolver.unregistrations.get() == 1 && Handler.delayedCount() == 0,
                        "close did not unregister/cancel");
            });
            run("close_cancels_delayed_recovery", env -> {
                env.resolver.failQueries.set(Integer.MAX_VALUE);
                Recorder recorder = env.watch();
                settle();
                int eventsBefore = recorder.values.size() + recorder.unavailable;
                env.closeObserver(0);
                drainRetries();
                env.resolver.emitChange();
                settle();
                expect(env.resolver.queries.get() == 1 && Handler.delayedCount() == 0
                                && eventsBefore == recorder.values.size() + recorder.unavailable,
                        "close allowed retry/notification callbacks: " + recorder);
            });
            run("new_observer_ignores_old_observer_reply", env -> {
                env.store(true);
                Gate gate = env.resolver.blockNextQuery();
                Recorder old = env.watch();
                gate.awaitStarted();
                env.closeObserver(0);
                Recorder fresh = env.watch();
                gate.release.countDown();
                settle();
                expect(old.values.isEmpty() && old.unavailable == 0
                                && fresh.values.equals(Collections.singletonList(true)),
                        "old observer contaminated a new lifecycle: old=" + old + " new=" + fresh);
            });
            run("same_true_is_redelivered_after_unavailable", env -> {
                env.store(true);
                Recorder recorder = env.watch();
                settle();
                env.resolver.failQueries.set(1);
                env.resolver.emitChange();
                settle();
                boolean noFakeOff = recorder.values.equals(Collections.singletonList(true)) && recorder.unavailable == 1;
                drainRetries();
                expect(noFakeOff && recorder.values.equals(Arrays.asList(true, true))
                                && env.resolver.queries.get() == 3 && Handler.delayedCount() == 0,
                        "unchanged true failed to resume after unavailable: " + recorder);
            });
            if (registered(MEMBERSHIP_KEY)) {
                run("new_feature_missing_defaults_false_without_changing_download", env -> {
                    env.store(true);
                    expect(!FeaturePreferences.get(env, MEMBERSHIP_KEY), "new missing key must default OFF");
                    expect(!env.prefs().contains(MEMBERSHIP_KEY), "default read wrote a new feature choice");
                    expect(FeaturePreferences.get(env, KEY), "new default changed the explicit download choice");
                    Recorder recorder = env.watch();
                    settle();
                    expect(recorder.snapshots.size() == 1, "provider did not return one complete feature snapshot");
                    Map<String, Boolean> snapshot = recorder.snapshots.get(0);
                    expect(snapshot.size() == FeaturePreferences.all().size()
                                    && Boolean.TRUE.equals(snapshot.get(KEY))
                                    && Boolean.FALSE.equals(snapshot.get(MEMBERSHIP_KEY)),
                            "dynamic provider snapshot lost a registered feature: " + snapshot);
                    expect(env.resolver.lastRowCount == FeaturePreferences.all().size(),
                            "provider fixture did not expose every registry row");
                    expect(!env.prefs().contains(MEMBERSHIP_KEY), "host observation persisted a default");
                });
                run("new_feature_toggle_preserves_download_choice", env -> {
                    for (boolean download : new boolean[]{false, true}) {
                        env.store(download);
                        env.prefs().putFixture(MEMBERSHIP_KEY, false);
                        resetField("confirmed", null, true);
                        expect(FeaturePreferences.set(env, MEMBERSHIP_KEY, true), "new feature ON save rejected");
                        settle();
                        expect(FeaturePreferences.get(env, KEY) == download
                                        && Boolean.valueOf(download).equals(env.prefs().diskValue(KEY)),
                                "new feature ON changed the saved download choice");
                        expect(FeaturePreferences.get(env, MEMBERSHIP_KEY), "new feature ON was not retained");
                        expect(FeaturePreferences.set(env, MEMBERSHIP_KEY, false), "new feature OFF save rejected");
                        settle();
                        expect(FeaturePreferences.get(env, KEY) == download
                                        && Boolean.valueOf(download).equals(env.prefs().diskValue(KEY)),
                                "new feature OFF changed the saved download choice");
                        expect(!FeaturePreferences.get(env, MEMBERSHIP_KEY)
                                        && Boolean.FALSE.equals(env.prefs().diskValue(MEMBERSHIP_KEY)),
                                "explicit new feature OFF was not retained");
                    }
                });
                run("independent_choices_survive_confirmed_recreation", env -> {
                    for (boolean download : new boolean[]{false, true}) {
                        for (boolean membership : new boolean[]{false, true}) {
                            // Start with opposite explicit choices so each production set must commit.
                            env.store(!download);
                            env.prefs().putFixture(MEMBERSHIP_KEY, !membership);
                            resetField("confirmed", null, true);
                            expect(FeaturePreferences.set(env, KEY, download), "download save rejected");
                            expect(FeaturePreferences.set(env, MEMBERSHIP_KEY, membership), "new feature save rejected");
                            settle();
                            env.prefs().reloadFromDisk();
                            resetField("confirmed", null, true);
                            expect(FeaturePreferences.get(env, KEY) == download
                                            && FeaturePreferences.get(env, MEMBERSHIP_KEY) == membership,
                                    "cache recreation mixed independent choices");
                            expect(Boolean.valueOf(download).equals(env.prefs().diskValue(KEY))
                                            && Boolean.valueOf(membership).equals(env.prefs().diskValue(MEMBERSHIP_KEY)),
                                    "fixture durable choices were overwritten");
                            Recorder recorder = env.watch();
                            settle();
                            expect(recorder.snapshots.size() == 1
                                            && Boolean.valueOf(download).equals(recorder.snapshots.get(0).get(KEY))
                                            && Boolean.valueOf(membership).equals(recorder.snapshots.get(0).get(MEMBERSHIP_KEY)),
                                    "recreated choices were not published together");
                            env.closeObserver(env.observers.size() - 1);
                        }
                    }
                });
            }
            if (refreshApi != null) {
                run("foreground_refresh_recovers_exhausted_observer_without_replacing_it", env -> {
                    env.store(true);
                    Recorder recorder = env.watch();
                    settle();
                    expect(recorder.values.equals(Collections.singletonList(true)), "initial true missing");
                    env.resolver.failQueries.set(Integer.MAX_VALUE);
                    env.resolver.emitChange();
                    settle();
                    drainRetries();
                    expect(env.resolver.queries.get() == 6 && recorder.unavailable == 1
                                    && recorder.values.equals(Collections.singletonList(true))
                                    && Handler.delayedCount() == 0,
                            "retry exhaustion did not retain the last authoritative value");
                    env.resolver.failQueries.set(0);
                    refreshApi.invoke(null, env.observers.get(0));
                    settle();
                    expect(env.resolver.queries.get() == 7
                                    && recorder.values.equals(Arrays.asList(true, true))
                                    && recorder.unavailable == 1
                                    && env.resolver.registrations.get() == 1
                                    && env.resolver.unregistrations.get() == 0
                                    && Handler.delayedCount() == 0,
                            "foreground refresh replaced observer or failed to restore true: " + recorder);
                });
            }
        } finally {
            ExecutorService io = io();
            io.shutdown();
            expect(io.awaitTermination(3, TimeUnit.SECONDS), "fixture IO did not terminate");
        }
        System.out.println("TOTAL\t" + passed + "\t" + failed);
        if (failed != 0) System.exit(1);
    }

    private static void run(String id, Scenario scenario) throws Exception {
        Env env = null;
        Throwable failure = null;
        long virtualTime = 0;
        try {
            env = new Env();
            scenario.run(env);
            virtualTime = Handler.virtualTimeMs();
        } catch (Throwable error) { failure = error; }
        finally {
            if (env != null) {
                try { env.close(); }
                catch (Throwable error) { if (failure == null) failure = error; else failure.addSuppressed(error); }
            }
        }
        if (failure == null) passed++; else failed++;
        String detail = failure == null ? "virtual_delay_ms=" + virtualTime
                : failure.getClass().getSimpleName() + ": " + failure.getMessage();
        System.out.println("CASE\t" + id + "\t" + (failure == null ? "PASS" : "FAIL") + "\t"
                + Base64.getEncoder().encodeToString(detail.getBytes(StandardCharsets.UTF_8)));
    }

    private static Method findRefreshApi() {
        try { return FeaturePreferences.class.getMethod("refreshHost", AutoCloseable.class); }
        catch (NoSuchMethodException absentInArchivedSource) { return null; }
    }
    private static boolean registered(String key) {
        for (FeaturePreferences.Feature feature : FeaturePreferences.all()) {
            if (feature.key.equals(key)) return true;
        }
        return false;
    }
    private static void expect(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
    }
    private static ExecutorService io() throws Exception {
        Field field = FeaturePreferences.class.getDeclaredField("IO");
        field.setAccessible(true);
        return (ExecutorService) field.get(null);
    }
    private static void resetField(String name, Object value, boolean required) throws Exception {
        try {
            Field field = FeaturePreferences.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(null, value);
        } catch (NoSuchFieldException error) { if (required) throw error; }
    }
    private static void pumpUntil(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
        while (!condition.getAsBoolean()) {
            long remainingMs = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
            expect(remainingMs > 0 && Handler.runOne(Math.max(1L, remainingMs)), "bounded main/IO rendezvous timed out");
        }
    }
    private static void settle() throws Exception {
        // Fixed executor barriers, not polling: drain IO -> MAIN -> newly queued IO callbacks.
        for (int turn = 0; turn < 3; turn++) {
            AtomicBoolean barrier = new AtomicBoolean();
            io().execute(() -> MAIN.post(() -> barrier.set(true)));
            pumpUntil(barrier::get);
            Handler.runReady();
        }
    }
    private static void drainRetries() throws Exception {
        int turns = 0;
        while (Handler.advanceToNext()) {
            expect(++turns <= 10, "retry chain exceeded bounded scenario guard");
            Handler.runReady();
            settle();
        }
    }

    private static final class Env extends Context implements AutoCloseable {
        final Map<String, MemoryPreferences> stores = new LinkedHashMap<>();
        final Resolver resolver = new Resolver(this);
        final List<AutoCloseable> observers = new ArrayList<>();
        Env() throws Exception {
            resetField("confirmed", null, true);
            resetField("notification", null, false); // Old revision legitimately has no notifier field.
            Handler.reset();
        }
        @Override public String getPackageName() { return ExportProtocol.MODULE; }
        @Override public synchronized SharedPreferences getSharedPreferences(String name, int mode) {
            return stores.computeIfAbsent(name, ignored -> new MemoryPreferences());
        }
        @Override public ContentResolver getContentResolver() { return resolver; }
        MemoryPreferences prefs() { return (MemoryPreferences) getSharedPreferences(PREFS, MODE_PRIVATE); }
        void store(Object value) { prefs().putFixture(KEY, value); }
        Recorder watch() {
            Recorder recorder = new Recorder();
            observers.add(FeaturePreferences.observeHost(this, recorder.callback()));
            return recorder;
        }
        void closeObserver(int index) throws Exception { observers.get(index).close(); }
        @Override public void close() throws Exception {
            if (resolver.gate != null) resolver.gate.release.countDown();
            for (AutoCloseable observer : observers) observer.close();
            settle();
            resetField("notification", null, false);
            Handler.reset();
            resetField("confirmed", null, true);
        }
    }

    private static final class MemoryPreferences implements SharedPreferences {
        private final Map<String, Object> memory = new LinkedHashMap<>();
        private final Map<String, Object> disk = new LinkedHashMap<>();
        final AtomicInteger failCommits = new AtomicInteger();
        @Override public synchronized boolean getBoolean(String key, boolean fallback) {
            if (!memory.containsKey(key)) return fallback;
            Object value = memory.get(key);
            if (!(value instanceof Boolean)) throw new ClassCastException("fixture saved value is not boolean");
            return (Boolean) value;
        }
        @Override public synchronized boolean contains(String key) { return memory.containsKey(key); }
        synchronized Object diskValue(String key) { return disk.get(key); }
        synchronized void putFixture(String key, Object value) { memory.put(key, value); disk.put(key, value); }
        synchronized void reloadFromDisk() { memory.clear(); memory.putAll(disk); }
        @Override public Editor edit() {
            return new Editor() {
                private final Map<String, Object> changes = new LinkedHashMap<>();
                @Override public Editor putBoolean(String key, boolean value) { changes.put(key, value); return this; }
                @Override public Editor remove(String key) { changes.put(key, null); return this; }
                @Override public boolean commit() {
                    synchronized (MemoryPreferences.this) {
                        for (Map.Entry<String, Object> change : changes.entrySet()) {
                            if (change.getValue() == null) memory.remove(change.getKey());
                            else memory.put(change.getKey(), change.getValue());
                        }
                        // Android commit(false) may already have changed its in-memory snapshot.
                        if (takeFailure(failCommits)) return false;
                        disk.clear(); disk.putAll(memory);
                        return true;
                    }
                }
                @Override public void apply() { commit(); }
            };
        }
    }

    private static boolean takeFailure(AtomicInteger remaining) {
        return remaining.getAndUpdate(value -> value > 0 ? value - 1 : 0) > 0;
    }
    private static final class Gate {
        final CountDownLatch started = new CountDownLatch(1), release = new CountDownLatch(1);
        final AtomicBoolean claimed = new AtomicBoolean();
        void awaitStarted() throws InterruptedException {
            expect(started.await(3, TimeUnit.SECONDS), "query did not reach fixture gate");
        }
    }
    private static final class Resolver extends ContentResolver {
        final Env env;
        final AtomicInteger queries = new AtomicInteger(), registrations = new AtomicInteger();
        final AtomicInteger unregistrations = new AtomicInteger(), notifications = new AtomicInteger();
        final AtomicInteger failQueries = new AtomicInteger(), failRegistrations = new AtomicInteger();
        final AtomicInteger failNotifications = new AtomicInteger();
        final CopyOnWriteArrayList<ContentObserver> observers = new CopyOnWriteArrayList<>();
        final List<Boolean> deliveredValues = Collections.synchronizedList(new ArrayList<>());
        volatile Gate gate;
        volatile int lastRowCount;
        Resolver(Env env) { this.env = env; }
        Gate blockNextQuery() { gate = new Gate(); return gate; }
        @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
            expect(Looper.myLooper() != Looper.getMainLooper(), "production query ran on fixture main thread");
            queries.incrementAndGet();
            if (takeFailure(failQueries)) throw new IllegalStateException("injected provider unavailable");
            Map<String, Boolean> captured = new LinkedHashMap<>();
            for (FeaturePreferences.Feature feature : FeaturePreferences.all()) {
                captured.put(feature.key, env.prefs().getBoolean(feature.key, feature.defaultEnabled));
            }
            lastRowCount = captured.size();
            Gate current = gate;
            if (current != null && current.claimed.compareAndSet(false, true)) {
                current.started.countDown();
                try { expect(current.release.await(3, TimeUnit.SECONDS), "query gate timed out"); }
                catch (InterruptedException error) { Thread.currentThread().interrupt(); throw new IllegalStateException(error); }
            }
            return new Rows(captured);
        }
        @Override public void registerContentObserver(Uri uri, boolean descendants, ContentObserver observer) {
            expect(Looper.myLooper() == Looper.getMainLooper(), "observer registration was not on main");
            registrations.incrementAndGet();
            if (takeFailure(failRegistrations)) throw new SecurityException("injected registration failure");
            observers.addIfAbsent(observer);
        }
        @Override public void unregisterContentObserver(ContentObserver observer) {
            unregistrations.incrementAndGet(); observers.remove(observer);
        }
        @Override public void notifyChange(Uri uri, ContentObserver observer, int flags) {
            notifications.incrementAndGet();
            if (takeFailure(failNotifications)) throw new IllegalStateException("injected notify failure");
            expect(FeaturePreferences.URI.equals(uri), "wrong invalidation URI");
            deliveredValues.add(env.prefs().getBoolean(KEY, false));
            emitChange();
        }
        void emitChange() { for (ContentObserver observer : observers) observer.dispatchChange(false); }
    }
    private static final class Rows implements Cursor {
        final List<Map.Entry<String, Boolean>> entries;
        int position = -1;
        Rows(Map<String, Boolean> values) { entries = new ArrayList<>(values.entrySet()); }
        @Override public int getCount() { return entries.size(); }
        @Override public int getColumnIndexOrThrow(String name) {
            if ("key".equals(name)) return 0;
            if ("enabled".equals(name)) return 1;
            throw new IllegalArgumentException(name);
        }
        @Override public boolean moveToNext() {
            if (position < entries.size()) position++;
            return position < entries.size();
        }
        @Override public String getString(int column) {
            expect(column == 0, "unexpected string column");
            return entries.get(position).getKey();
        }
        @Override public int getInt(int column) {
            expect(column == 1, "unexpected integer column");
            return entries.get(position).getValue() ? 1 : 0;
        }
        @Override public boolean isNull(int column) { return false; }
        @Override public void close() {}
    }
    private static final class Recorder implements InvocationHandler {
        final List<Boolean> values = new ArrayList<>();
        final List<Map<String, Boolean>> snapshots = new ArrayList<>();
        int unavailable;
        FeaturePreferences.Callback callback() {
            // Dynamic proxy permits the exact same tests to compile against pre-onUnavailable sources.
            return (FeaturePreferences.Callback) Proxy.newProxyInstance(FeaturePreferences.Callback.class.getClassLoader(),
                    new Class<?>[]{FeaturePreferences.Callback.class}, this);
        }
        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            expect(Looper.myLooper() == Looper.getMainLooper(), "callback did not run on main");
            if (method.getName().equals("onFeatures")) {
                Map<String, Boolean> snapshot = new LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : ((Map<?, ?>) args[0]).entrySet()) {
                    expect(entry.getKey() instanceof String && entry.getValue() instanceof Boolean,
                            "feature snapshot has invalid fixture values");
                    snapshot.put((String) entry.getKey(), (Boolean) entry.getValue());
                }
                snapshots.add(Collections.unmodifiableMap(snapshot));
                values.add(Boolean.TRUE.equals(snapshot.get(KEY)));
            } else if (method.getName().equals("onUnavailable")) {
                unavailable++;
            } else if (method.getName().equals("toString")) return "fixture callback";
            else if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
            else if (method.getName().equals("equals")) return args != null && args[0] == proxy;
            else throw new AssertionError("unexpected callback method: " + method);
            return null;
        }
        @Override public String toString() { return "features=" + values + ", unavailable=" + unavailable; }
    }
}

/** Only application constants/logging are stubbed; FeaturePreferences itself is copied byte-for-byte. */
final class ExportProtocol { static final String MODULE = "io.github.caixukun6817.fanqieassistant"; }
final class ExportDiagnostics { static void event(String name, String detail) {} }
