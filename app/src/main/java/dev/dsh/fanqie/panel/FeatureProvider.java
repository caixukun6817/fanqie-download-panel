package dev.dsh.fanqie.panel;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.FileNotFoundException;
import java.util.Map;

/** Read-only, registered boolean switches. There is no cross-app configuration write API. */
public final class FeatureProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }

    private static void requireFeatures(Uri uri) {
        if (!FeaturePreferences.URI.equals(uri)) throw new IllegalArgumentException("Unknown features URI");
    }
    @Override public Cursor query(Uri uri, String[] projection, String selection,
                                   String[] selectionArgs, String sortOrder) {
        requireFeatures(uri);
        if (selection != null || selectionArgs != null || sortOrder != null)
            throw new IllegalArgumentException("Features have no selection or order");
        if (projection != null && (projection.length != 2
                || !FeaturePreferences.KEY.equals(projection[0]) || !FeaturePreferences.ENABLED.equals(projection[1])))
            throw new IllegalArgumentException("Features expose only key and enabled");
        if (getContext() == null) throw new IllegalStateException("Feature context unavailable");
        MatrixCursor cursor = new MatrixCursor(new String[]{FeaturePreferences.KEY, FeaturePreferences.ENABLED},
                FeaturePreferences.all().size());
        for (Map.Entry<String, Boolean> entry : FeaturePreferences.snapshot(getContext()).entrySet())
            cursor.addRow(new Object[]{entry.getKey(), Boolean.TRUE.equals(entry.getValue()) ? 1 : 0});
        cursor.setNotificationUri(getContext().getContentResolver(), FeaturePreferences.URI);
        return cursor;
    }
    @Override public String getType(Uri uri) {
        requireFeatures(uri);
        return "vnd.android.cursor.dir/vnd." + ExportProtocol.MODULE + ".feature";
    }
    @Override public Uri insert(Uri uri, ContentValues values) { throw readOnly(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { throw readOnly(); }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { throw readOnly(); }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        throw new FileNotFoundException("Features have no files");
    }
    private static UnsupportedOperationException readOnly() {
        return new UnsupportedOperationException("Features are read only");
    }
}
