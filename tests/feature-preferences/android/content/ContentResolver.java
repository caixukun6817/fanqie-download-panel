package android.content;

import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;

public abstract class ContentResolver {
    public abstract Cursor query(Uri uri, String[] projection, String selection,
                                 String[] selectionArgs, String sortOrder);
    public abstract void registerContentObserver(Uri uri, boolean descendants, ContentObserver observer);
    public abstract void unregisterContentObserver(ContentObserver observer);
    public abstract void notifyChange(Uri uri, ContentObserver observer, int flags);
}
