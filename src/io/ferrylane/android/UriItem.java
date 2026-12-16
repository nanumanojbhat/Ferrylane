package io.ferrylane.android;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import io.ferrylane.core.Item;
import java.io.FileInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

final class UriItem extends Item {
    private final ContentResolver resolver;
    final Uri uri;

    private UriItem(ContentResolver r, Uri uri, String path, long size, String mime) {
        super(path, size, mime);
        this.resolver = r;
        this.uri = uri;
    }

    static UriItem of(ContentResolver r, Uri uri, String folder) {
        String name = null;
        long size = -1;
        try (Cursor c = r.query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int s = c.getColumnIndex(OpenableColumns.SIZE);
                if (n >= 0) name = c.getString(n);
                if (s >= 0 && !c.isNull(s)) size = c.getLong(s);
            }
        } catch (RuntimeException ignored) {
        }
        if (name == null || name.isEmpty()) name = uri.getLastPathSegment();
        if (name == null || name.isEmpty()) name = "file";
        name = name.replace('/', '_');
        try (ParcelFileDescriptor fd = r.openFileDescriptor(uri, "r")) {
            if (fd != null && fd.getStatSize() >= 0) size = fd.getStatSize();
        } catch (java.io.FileNotFoundException | SecurityException e) {
            throw new IllegalStateException("unreadable: " + uri, e);
        } catch (IOException | RuntimeException ignored) {
        }
        if (size < 0) {
            try (InputStream in = r.openInputStream(uri)) {
                byte[] buf = new byte[65536];
                long total = 0;
                for (int n; in != null && (n = in.read(buf)) >= 0; ) total += n;
                if (in != null) size = total;
            } catch (IOException | RuntimeException ignored) {
            }
        }
        return new UriItem(r, uri, folder + name, size, r.getType(uri));
    }

    @Override public InputStream open(long offset) throws IOException {
        ParcelFileDescriptor fd;
        try {
            fd = resolver.openFileDescriptor(uri, "r");
        } catch (SecurityException e) {
            throw new IOException("permission to read the file expired", e);
        }
        if (fd == null) throw new IOException("cannot open " + uri);
        FileInputStream in = new ParcelFileDescriptor.AutoCloseInputStream(fd);
        if (offset > 0) {
            try {
                in.getChannel().position(offset);
            } catch (IOException notSeekable) {
                try { in.skipNBytes(offset); } catch (IOException e) { in.close(); throw e; }
            }
        }
        return new FilterInputStream(in) {};
    }
}
