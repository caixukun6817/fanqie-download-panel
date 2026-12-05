package android.database;

public interface Cursor extends AutoCloseable {
    int getCount();
    int getColumnIndexOrThrow(String name);
    boolean moveToNext();
    String getString(int column);
    int getInt(int column);
    boolean isNull(int column);
    @Override void close();
}
