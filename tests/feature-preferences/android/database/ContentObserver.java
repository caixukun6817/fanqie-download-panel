package android.database;

import android.os.Handler;

public abstract class ContentObserver {
    private final Handler handler;
    public ContentObserver(Handler handler) { this.handler = handler; }
    public void onChange(boolean selfChange) {}
    public final void dispatchChange(boolean selfChange) {
        handler.post(() -> onChange(selfChange));
    }
}
