package io.ferrylane.core;

import java.io.IOException;
import java.io.InputStream;

public abstract class Item {
    private static final java.util.concurrent.atomic.AtomicInteger IDS = new java.util.concurrent.atomic.AtomicInteger();
    public final int id = IDS.incrementAndGet();
    public volatile long done;
    public volatile boolean fetched;
    public final String path;
    public final long size;
    public final String mime;

    protected Item(String path, long size, String mime) {
        this.path = path;
        this.size = size;
        this.mime = mime == null || mime.indexOf('\r') >= 0 || mime.indexOf('\n') >= 0 ? "application/octet-stream" : mime;
    }

    public String name() { return path.substring(path.lastIndexOf('/') + 1); }

    public abstract InputStream open(long offset) throws IOException;
}
