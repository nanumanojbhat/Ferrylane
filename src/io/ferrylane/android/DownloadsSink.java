package io.ferrylane.android;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import io.ferrylane.core.Item;
import io.ferrylane.core.Sink;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class DownloadsSink implements Sink {
    static final Map<String, Uri> SAVED = new ConcurrentHashMap<>();
    private final ContentResolver resolver;

    DownloadsSink(ContentResolver r) { resolver = r; }

    @Override public Target create(String name, String mime) throws IOException {
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Ferrylane");
        v.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
        if (uri == null) throw new IOException("cannot create " + name);
        return new Target() {
            private String saved = name;

            @Override public OutputStream stream() throws IOException {
                OutputStream out = resolver.openOutputStream(uri);
                if (out == null) throw new IOException("cannot write " + name);
                return out;
            }

            @Override public void commit() {
                ContentValues done = new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                try {
                    resolver.update(uri, done, null, null);
                } catch (IllegalStateException tooManyCopies) {
                    int dot = name.lastIndexOf('.');
                    if (dot <= 0) dot = name.length();
                    saved = name.substring(0, dot) + "-" + System.currentTimeMillis() + name.substring(dot);
                    done.put(MediaStore.MediaColumns.DISPLAY_NAME, saved);
                    resolver.update(uri, done, null, null);
                }
                try (Cursor c = resolver.query(uri, new String[]{MediaStore.MediaColumns.DISPLAY_NAME},
                        null, null, null)) {
                    if (c != null && c.moveToFirst() && c.getString(0) != null) saved = c.getString(0);
                } catch (RuntimeException ignored) {
                }
                SAVED.put(saved, uri);
            }

            @Override public String savedName() { return saved; }

            @Override public Item share() {
                try {
                    return UriItem.of(resolver, uri, "");
                } catch (RuntimeException unreadable) {
                    return null;
                }
            }

            @Override public void abort() { resolver.delete(uri, null, null); }
        };
    }
}
