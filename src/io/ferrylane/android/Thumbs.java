package io.ferrylane.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.Size;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class Thumbs {
    private static final LruCache<Integer, Bitmap> CACHE =
            new LruCache<Integer, Bitmap>((int) Math.min(48 << 20, Runtime.getRuntime().maxMemory() / 8)) {
                @Override protected int sizeOf(Integer k, Bitmap b) { return b.getByteCount(); }
            };
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static void into(Context context, UriItem item, TileView tile) {
        Bitmap cached = CACHE.get(item.id);
        if (cached != null) { tile.picture(item.id, cached); return; }
        Context app = context.getApplicationContext();
        POOL.execute(() -> {
            if (tile.itemId() != item.id) return;
            try {
                Bitmap b = app.getContentResolver().loadThumbnail(item.uri, new Size(320, 320), null);
                CACHE.put(item.id, b);
                MAIN.post(() -> tile.picture(item.id, b));
            } catch (Exception noThumbnail) {
            }
        });
    }

    static void clear() { CACHE.evictAll(); }
}
