package android.os;

import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;

/** Controllable JVM event loop: virtual delayed time, real bounded condition waits for IO posts. */
public final class Handler {
    private static final Object MONITOR = new Object();
    private static final PriorityQueue<Event> EVENTS = new PriorityQueue<>();
    private static final List<Long> DELAYS = new ArrayList<>();
    private static long now, sequence;
    private final Looper looper;

    private static final class Event implements Comparable<Event> {
        final Handler handler;
        final Runnable runnable;
        final long due, order;
        Event(Handler handler, Runnable runnable, long due, long order) {
            this.handler = handler; this.runnable = runnable; this.due = due; this.order = order;
        }
        @Override public int compareTo(Event other) {
            int time = Long.compare(due, other.due);
            return time != 0 ? time : Long.compare(order, other.order);
        }
    }

    public Handler(Looper looper) { this.looper = looper; }
    public boolean post(Runnable runnable) { return enqueue(runnable, 0); }
    public boolean postDelayed(Runnable runnable, long delay) {
        if (delay < 0) throw new IllegalArgumentException("negative fixture delay");
        synchronized (MONITOR) { DELAYS.add(delay); }
        return enqueue(runnable, delay);
    }
    private boolean enqueue(Runnable runnable, long delay) {
        if (looper != Looper.getMainLooper()) throw new AssertionError("only main looper is modelled");
        synchronized (MONITOR) {
            EVENTS.add(new Event(this, runnable, now + delay, ++sequence));
            MONITOR.notifyAll();
        }
        return true;
    }
    public void removeCallbacks(Runnable runnable) {
        synchronized (MONITOR) { EVENTS.removeIf(e -> e.handler == this && e.runnable == runnable); }
    }
    public static boolean runOne(long timeoutMs) throws InterruptedException {
        if (Looper.myLooper() != Looper.getMainLooper()) throw new AssertionError("not fixture main thread");
        long deadline = System.nanoTime() + timeoutMs * 1_000_000L;
        Event event;
        synchronized (MONITOR) {
            while (true) {
                event = EVENTS.peek();
                if (event != null && event.due <= now) { EVENTS.remove(); break; }
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) return false;
                MONITOR.wait(remaining / 1_000_000L, (int) (remaining % 1_000_000L));
            }
        }
        event.runnable.run();
        return true;
    }
    public static void runReady() throws InterruptedException {
        int steps = 0;
        while (runOne(0)) if (++steps > 10_000) throw new AssertionError("unbounded ready callbacks");
    }
    public static boolean advanceToNext() {
        synchronized (MONITOR) {
            Event event = EVENTS.peek();
            if (event == null) return false;
            if (event.due <= now) throw new AssertionError("settle ready callbacks before advancing time");
            now = event.due;
            return true;
        }
    }
    public static int delayedCount() {
        synchronized (MONITOR) { return (int) EVENTS.stream().filter(e -> e.due > now).count(); }
    }
    public static List<Long> scheduledDelays() {
        synchronized (MONITOR) { return new ArrayList<>(DELAYS); }
    }
    public static long virtualTimeMs() { synchronized (MONITOR) { return now; } }
    public static void reset() {
        synchronized (MONITOR) { EVENTS.clear(); DELAYS.clear(); now = 0; sequence = 0; }
    }
}
