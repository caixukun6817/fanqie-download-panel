package dev.dsh.fanqie.panel;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.FileNotFoundException;

/** Publicly readable appearance enum. No path, file, permission grant, task or write API. */
public final class ThemeProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }

    private static void requireTheme(Uri uri) {
        if (!ThemePreferences.URI.equals(uri)) throw new IllegalArgumentException("Unknown appearance URI");
    }
    @Override public Cursor query(Uri uri, String[] projection, String selection,
                                  String[] selectionArgs, String sortOrder) {
        requireTheme(uri);
        if (selection != null || selectionArgs != null || sortOrder != null)
            throw new IllegalArgumentException("Appearance queries have no selection or order");
        if (projection != null && (projection.length != 1 || !ThemePreferences.COLUMN.equals(projection[0])))
            throw new IllegalArgumentException("Appearance exposes only mode");
        MatrixCursor cursor = new MatrixCursor(new String[]{ThemePreferences.COLUMN}, 1);
        cursor.addRow(new Object[]{ThemePreferences.get(getContext())});
        if (getContext() != null) cursor.setNotificationUri(getContext().getContentResolver(), ThemePreferences.URI);
        return cursor;
    }
    @Override public String getType(Uri uri) {
        requireTheme(uri);
        return "vnd.android.cursor.item/vnd." + ExportProtocol.MODULE + ".theme";
    }
    @Override public Uri insert(Uri uri, ContentValues values) { throw readOnly(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { throw readOnly(); }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { throw readOnly(); }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        throw new FileNotFoundException("Appearance has no files");
    }
    private static UnsupportedOperationException readOnly() {
        return new UnsupportedOperationException("Appearance is read only");
    }
}
