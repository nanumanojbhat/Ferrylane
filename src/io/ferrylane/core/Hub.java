package io.ferrylane.core;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class Hub {
    public final CopyOnWriteArrayList<Item> items = new CopyOnWriteArrayList<>();
    public final CopyOnWriteArrayList<String> outTexts = new CopyOnWriteArrayList<>();
    public final List<String> inbox = new CopyOnWriteArrayList<>();
    public final List<String> inTexts = new CopyOnWriteArrayList<>();
    public final AtomicLong sent = new AtomicLong();
    public final AtomicLong received = new AtomicLong();
    public final AtomicInteger active = new AtomicInteger();
    public volatile String token = newToken();
    public volatile String deviceName = "Android";
    public volatile String accent = "#5B5BD6";
    public volatile boolean allowReceive = true;
    public final java.util.concurrent.atomic.AtomicLong roomBytes = new java.util.concurrent.atomic.AtomicLong();
    public final java.util.Set<String> heartedBy = java.util.concurrent.ConcurrentHashMap.newKeySet();
    public final java.util.concurrent.ConcurrentHashMap<String, Integer> hearts = new java.util.concurrent.ConcurrentHashMap<>();
    public volatile java.io.File app;
    public volatile boolean room;
    public volatile long lastAction;
    public volatile long lastSeen;
    public final AtomicInteger delivered = new AtomicInteger();
    public final AtomicInteger arrivals = new AtomicInteger();

    public static String newToken() {
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format("%02x", x & 255));
        return s.toString();
    }

    public interface Log { void add(boolean sent, String name, long size); }
    public volatile Log log;

    void record(boolean sent, String name, long size) {
        Log l = log;
        if (l != null) try { l.add(sent, name, size); } catch (RuntimeException ignored) {}
    }

    public List<Item> snapshot() { return new ArrayList<>(items); }
}
