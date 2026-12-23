package io.ferrylane.core;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class Server implements Closeable {
    private static final int BUF = 256 * 1024;
    private static final int MAX_HEADER = 16 * 1024;
    private static final int MAX_TEXT = 256 * 1024;
    private static final long ROOM_CAP = 2L << 30;
    private static final ThreadLocal<String> PEER = new ThreadLocal<>();

    private final Hub hub;
    private final Sink sink;
    private final byte[] page;
    private final ServerSocket socket;
    private final Set<Socket> open = ConcurrentHashMap.newKeySet();
    private final ExecutorService pool =
            new ThreadPoolExecutor(0, 48, 30, TimeUnit.SECONDS, new SynchronousQueue<>());
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();
    private final Map<String, Integer> pending = new ConcurrentHashMap<>();
    private static final int MAX_PENDING = 8;
    public static volatile long stallMillis = 5 * 60_000L;
    private final Thread acceptor;

    public Server(Hub hub, Sink sink, byte[] page, ServerSocket socket, int preferredPort) throws IOException {
        this.hub = hub;
        this.sink = sink;
        this.page = page;
        this.socket = socket;
        socket.setReuseAddress(true);
        try {
            socket.bind(new InetSocketAddress(preferredPort));
        } catch (IOException busy) {
            socket.bind(new InetSocketAddress(0));
        }
        acceptor = new Thread(this::acceptLoop, "ferrylane-accept");
        acceptor.setDaemon(true);
        acceptor.start();
    }

    public int port() { return socket.getLocalPort(); }

    private void acceptLoop() {
        while (!socket.isClosed()) {
            Socket s = null;
            try {
                s = socket.accept();
                final Socket c = s;
                open.add(c);
                pool.execute(() -> serve(c));
            } catch (Exception e) {
                if (s != null) { open.remove(s); quietly(s); }
                else try { Thread.sleep(100); } catch (InterruptedException stop) { return; }
            }
        }
    }

    @Override public void close() {
        try { socket.close(); } catch (IOException ignored) {}
        try { acceptor.join(500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        new Thread(() -> { for (Socket s : open) quietly(s); }, "ferrylane-close").start();
        pool.shutdownNow();
        timer.shutdownNow();
    }

    private static void quietly(Socket s) { try { s.close(); } catch (IOException ignored) {} }

    private void serve(Socket s) {
        String peer = String.valueOf(s.getInetAddress());
        PEER.set(peer);
        boolean waiting = true;
        ScheduledFuture<?> deadline = null, watch = null;
        try {
            if (pending.merge(peer, 1, Integer::sum) > MAX_PENDING) return;
            deadline = timer.schedule(() -> new Thread(() -> quietly(s), "ferrylane-deadline").start(), 20, TimeUnit.SECONDS);
            s.setSoTimeout(60_000);
            s.setTcpNoDelay(true);
            s.setSendBufferSize(1 << 20);
            s.setReceiveBufferSize(1 << 20);
            InputStream in = new BufferedInputStream(s.getInputStream(), BUF);
            Watched sending = new Watched(s.getOutputStream());
            OutputStream out = new BufferedOutputStream(sending, BUF);
            String line = readLine(in);
            if (line == null) return;
            String[] req = line.split(" ");
            if (req.length < 2) return;
            Map<String, String> headers = new HashMap<>();
            int total = 0;
            for (String h; (h = readLine(in)) != null && !h.isEmpty(); ) {
                total += h.length();
                if (total > MAX_HEADER) return;
                int c = h.indexOf(':');
                if (c > 0) headers.put(h.substring(0, c).trim().toLowerCase(Locale.ROOT), h.substring(c + 1).trim());
            }
            if (allowed(req[1])) {
                deadline.cancel(false);
                release(peer);
                waiting = false;
                long every = Math.max(50, Math.min(10_000, stallMillis / 4));
                watch = timer.scheduleWithFixedDelay(() -> {
                    long since = sending.since;
                    if (since != 0 && System.nanoTime() - since > stallMillis * 1_000_000L) {
                        new Thread(() -> quietly(s), "ferrylane-stall").start();
                    }
                }, every, every, TimeUnit.MILLISECONDS);
            }
            route(req[0], req[1], headers, in, out);
            out.flush();
        } catch (Exception ignored) {
        } finally {
            if (deadline != null) deadline.cancel(false);
            if (watch != null) watch.cancel(false);
            if (waiting) release(peer);
            open.remove(s);
            quietly(s);
        }
    }

    private boolean allowed(String target) {
        int q = target.indexOf('?');
        if (q >= 0) target = target.substring(0, q);
        String prefix = "/t/" + hub.token;
        return target.equals(prefix) || target.startsWith(prefix + "/");
    }

    private static final class Watched extends FilterOutputStream {
        volatile long since;

        Watched(OutputStream o) { super(o); }

        @Override public void write(int b) throws IOException { write(new byte[]{(byte) b}, 0, 1); }

        @Override public void write(byte[] b, int off, int len) throws IOException {
            since = System.nanoTime();
            try { out.write(b, off, len); } finally { since = 0; }
        }
    }

    private void release(String peer) {
        pending.computeIfPresent(peer, (k, v) -> v > 1 ? v - 1 : null);
    }

    private static void drain(InputStream in, long length) throws IOException {
        drain(in, Math.min(length, 1 << 20), 10);
    }

    private static void discard(InputStream in, long length) throws IOException {
        drain(in, Math.min(length, 2L << 30), 120);
    }

    private static void drain(InputStream in, long length, int seconds) throws IOException {
        byte[] buf = new byte[65536];
        long stop = System.nanoTime() + seconds * 1_000_000_000L;
        for (long left = length; left > 0 && System.nanoTime() < stop; ) {
            int n = in.read(buf, 0, (int) Math.min(buf.length, left));
            if (n < 0) return;
            left -= n;
        }
    }

    private void route(String method, String target, Map<String, String> h, InputStream in, OutputStream out)
            throws IOException {
        boolean known = allowed(target);
        String query = "";
        int q = target.indexOf('?');
        if (q >= 0) { query = target.substring(q + 1); target = target.substring(0, q); }
        String prefix = "/t/" + hub.token;
        if (!known) {
            error(out, "403 Forbidden");
            out.flush();
            drain(in, length(h));
            return;
        }
        String path = target.substring(prefix.length());
        hub.lastSeen = System.currentTimeMillis();
        if (!path.equals("/list.json")) hub.lastAction = hub.lastSeen;
        boolean head = method.equals("HEAD");
        boolean get = head || method.equals("GET");

        if (get && path.isEmpty()) {
            header(out, "302 Found", "Location: " + prefix + "/", "Content-Length: 0");
        } else if (get && path.equals("/")) {
            bytes(out, "text/html; charset=utf-8", page, head);
        } else if (get && path.equals("/list.json")) {
            bytes(out, "application/json", listJson().getBytes(StandardCharsets.UTF_8), head);
        } else if (get && path.equals("/speed")) {
            long n = 4L << 20;
            int at = query.indexOf("bytes=");
            if (at >= 0) {
                try { n = Math.max(1, Math.min(16L << 20, Long.parseLong(query.substring(at + 6).split("&")[0]))); }
                catch (NumberFormatException ignored) { }
            }
            header(out, "200 OK", "Content-Type: application/octet-stream", "Cache-Control: no-store", "Content-Length: " + n);
            if (!head) {
                byte[] z = new byte[BUF];
                for (long left = n; left > 0; ) {
                    int k = (int) Math.min(z.length, left);
                    out.write(z, 0, k);
                    left -= k;
                }
            }
        } else if (get && path.startsWith("/f/")) {
            file(path.substring(3), query.contains("dl=1"), h.get("range"), head, out);
        } else if (get && path.equals("/app.apk") && hub.room && hub.app != null) {
            header(out, "200 OK", "Content-Type: application/vnd.android.package-archive",
                    "Content-Length: " + hub.app.length(), "Content-Disposition: attachment; filename=\"Ferrylane.apk\"");
            if (!head) java.nio.file.Files.copy(hub.app.toPath(), out);
        } else if (get && path.equals("/all.zip")) {
            zip(head, out);
        } else if (method.equals("POST") && !hub.allowReceive) {
            error(out, "403 Forbidden");
            out.flush();
            discard(in, length(h));
        } else if (method.equals("POST") && path.equals("/heart") && hub.room) {
            discard(in, length(h));
            String id = query.startsWith("id=") ? query.substring(3) : "";
            String who = PEER.get() + "|" + id;
            if (hub.heartedBy.add(who)) {
                for (Item x : hub.items) if (String.valueOf(x.id).equals(id)) hub.hearts.merge(id, 1, Integer::sum);
            }
            bytes(out, "application/json", "{\"ok\":true}".getBytes(StandardCharsets.UTF_8), false);
        } else if (method.equals("POST") && path.equals("/up")) {
            upload(query, h, in, out);
        } else if (method.equals("POST") && path.equals("/text")) {
            text(h, in, out);
        } else {
            if (method.equals("POST")) discard(in, length(h));
            error(out, "404 Not Found");
        }
    }

    private String listJson() {
        StringBuilder b = new StringBuilder("{\"device\":").append(json(hub.deviceName))
                .append(",\"accent\":").append(json(hub.accent))
                .append(",\"receive\":").append(hub.allowReceive)
                .append(",\"room\":").append(hub.room)
                .append(",\"app\":").append(hub.room && hub.app != null)
                .append(",\"files\":[");
        List<Item> items = hub.snapshot();
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            if (i > 0) b.append(',');
            b.append("{\"id\":").append(it.id)
             .append(",\"name\":").append(json(it.path))
             .append(",\"size\":").append(it.size)
             .append(",\"mime\":").append(json(it.mime))
             .append(",\"hearts\":").append(hub.hearts.getOrDefault(String.valueOf(it.id), 0)).append('}');
        }
        b.append("],\"texts\":[");
        int n = 0;
        for (String t : hub.outTexts) {
            if (n++ > 0) b.append(',');
            b.append(json(t));
        }
        return b.append("]}").toString();
    }

    static String json(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 32) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    private void file(String index, boolean download, String range, boolean head, OutputStream out)
            throws IOException {
        Item it = null;
        int cut = index.indexOf('/');
        String id = cut < 0 ? index : index.substring(0, cut);
        for (Item x : hub.items) if (String.valueOf(x.id).equals(id)) it = x;
        if (it == null) { error(out, "404 Not Found"); return; }
        long start = 0, end = it.size - 1;
        boolean partial = false;
        if (range != null && it.size >= 0 && range.startsWith("bytes=") && range.indexOf(',') < 0) {
            try {
                String r = range.substring(6).trim();
                int dash = r.indexOf('-');
                String a = r.substring(0, dash), z = r.substring(dash + 1);
                long from, to = it.size - 1;
                if (a.isEmpty()) {
                    from = Math.max(0, it.size - Long.parseLong(z));
                } else {
                    from = Long.parseLong(a);
                    if (!z.isEmpty()) to = Math.min(to, Long.parseLong(z));
                }
                if (from >= it.size || from > to) {
                    header(out, "416 Range Not Satisfiable", "Content-Range: bytes */" + it.size, "Content-Length: 0");
                    return;
                }
                start = from;
                end = to;
                partial = true;
            } catch (RuntimeException malformed) {
            }
        }
        boolean inline = !download && (it.mime.startsWith("video/") || it.mime.startsWith("audio/")
                || it.mime.equals("text/vcard") || it.mime.equals("text/x-vcard") || it.mime.equals("text/calendar")
                || (it.mime.startsWith("image/") && !it.mime.contains("svg")));
        String disposition = "Content-Disposition: " + (inline ? "inline" : "attachment")
                + "; filename*=UTF-8''" + encode(it.name());
        String type = "Content-Type: " + it.mime;
        InputStream src = null;
        try {
            if (!head) src = it.open(start);
        } catch (IOException | RuntimeException gone) {
            error(out, "404 Not Found");
            return;
        }
        final Item item = it;
        try (InputStream stream = src) {
            if (it.size < 0) {
                header(out, "200 OK", type, disposition, "Content-Security-Policy: sandbox; default-src 'none'", "Transfer-Encoding: chunked");
            } else if (partial) {
                header(out, "206 Partial Content", type, disposition, "Content-Security-Policy: sandbox; default-src 'none'", "Accept-Ranges: bytes",
                        "Content-Range: bytes " + start + "-" + end + "/" + it.size,
                        "Content-Length: " + (end - start + 1));
            } else {
                header(out, "200 OK", type, disposition, "Content-Security-Policy: sandbox; default-src 'none'", "Accept-Ranges: bytes", "Content-Length: " + it.size);
            }
            if (head) return;
            OutputStream body = it.size < 0 ? new Chunked(out) : out;
            hub.active.incrementAndGet();
            try {
                long left = it.size < 0 ? Long.MAX_VALUE : end - start + 1;
                byte[] buf = new byte[BUF];
                while (left > 0) {
                    int n = stream.read(buf, 0, (int) Math.min(buf.length, left));
                    if (n < 0) break;
                    body.write(buf, 0, n);
                    left -= n;
                    hub.sent.addAndGet(n);
                    hub.lastAction = System.currentTimeMillis();
                    if (item.size > 0 && start <= item.done) item.done = Math.max(item.done, end + 1 - left);
                }
                if (item.size < 0) out.write("0\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
                if (item.size < 0 || (left == 0 && end == item.size - 1 && item.done >= item.size)) fetched(item);
                if (download && !partial && (item.size < 0 || left == 0)) {
                    out.flush();
                    hub.delivered.incrementAndGet();
                }
            } finally {
                hub.active.decrementAndGet();
            }
        }
    }

    private void fetched(Item item) {
        synchronized (item) {
            if (item.fetched) return;
            item.fetched = true;
        }
        hub.record(true, item.name(), item.size >= 0 ? item.size : item.done);
    }

    private void zip(boolean head, OutputStream out) throws IOException {
        header(out, "200 OK", "Content-Type: application/zip", "Transfer-Encoding: chunked",
                "Content-Disposition: attachment; filename=\"Ferrylane.zip\"");
        if (head) return;
        hub.active.incrementAndGet();
        Runnable zipper = null;
        try {
            class Zip extends ZipOutputStream {
                Zip(OutputStream o) { super(o); }
                void release() { def.end(); }
            }
            Zip z = new Zip(new Chunked(out));
            zipper = z::release;
            z.setLevel(Deflater.NO_COMPRESSION);
            Set<String> used = Names.newSet();
            byte[] buf = new byte[BUF];
            List<Item> zipped = new java.util.ArrayList<>();
            for (Item it : hub.snapshot()) {
                try (InputStream src = it.open(0)) {
                    z.putNextEntry(new ZipEntry(Names.unique(Names.safePath(it.path), used)));
                    long got = 0;
                    for (int n; (n = src.read(buf)) >= 0; ) {
                        z.write(buf, 0, n);
                        got += n;
                        it.done = got;
                        hub.sent.addAndGet(n);
                        hub.lastAction = System.currentTimeMillis();
                    }
                    if (it.size >= 0 && got != it.size) throw new IOException("short read: " + it.path);
                    z.closeEntry();
                    zipped.add(it);
                }
            }
            z.finish();
            out.write("0\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
            out.flush();
            for (Item it : zipped) fetched(it);
            hub.delivered.incrementAndGet();
        } finally {
            if (zipper != null) zipper.run();
            hub.active.decrementAndGet();
        }
    }

    private static final class Chunked extends FilterOutputStream {
        Chunked(OutputStream o) { super(o); }

        @Override public void write(int b) throws IOException { write(new byte[]{(byte) b}, 0, 1); }

        @Override public void write(byte[] b, int off, int len) throws IOException {
            if (len == 0) return;
            out.write((Integer.toHexString(len) + "\r\n").getBytes(StandardCharsets.ISO_8859_1));
            out.write(b, off, len);
            out.write('\r');
            out.write('\n');
        }
    }

    private void upload(String query, Map<String, String> h, InputStream in, OutputStream out) throws IOException {
        long length = length(h);
        if (length < 0) { error(out, "411 Length Required"); return; }
        String name = "file";
        for (String kv : query.split("&")) {
            if (kv.startsWith("name=")) {
                try { name = URLDecoder.decode(kv.substring(5), "UTF-8"); } catch (IllegalArgumentException bad) { name = "file"; }
            }
        }
        name = Names.safe(name);
        String mime = h.getOrDefault("content-type", "application/octet-stream");
        if (hub.room && hub.roomBytes.get() + length > ROOM_CAP) {
            error(out, "507 Insufficient Storage");
            out.flush();
            discard(in, length);
            return;
        }
        Sink.Target target = null;
        boolean ok = false;
        long left = length;
        hub.active.incrementAndGet();
        try {
            target = sink.create(name, mime);
            try (OutputStream file = target.stream()) {
                byte[] buf = new byte[BUF];
                long win = System.nanoTime(), winGot = 0;
                while (left > 0) {
                    int n = in.read(buf, 0, (int) Math.min(buf.length, left));
                    if (n < 0) throw new IOException("upload cut off");
                    winGot += n;
                    if (System.nanoTime() - win > 30_000_000_000L) {
                        if (winGot < 30_000) throw new IOException("upload too slow");
                        win = System.nanoTime(); winGot = 0;
                    }
                    left -= n;
                    file.write(buf, 0, n);
                    hub.received.addAndGet(n);
                }
            }
            target.commit();
            ok = true;
        } catch (IOException | RuntimeException failed) {
            error(out, "507 Insufficient Storage");
            out.flush();
            discard(in, left);
            return;
        } finally {
            hub.active.decrementAndGet();
            if (!ok && target != null) target.abort();
        }
        String saved = target.savedName();
        if (saved != null) name = saved;
        hub.inbox.add(name);
        if (hub.room) {
            Item shared = target.share();
            if (shared != null) hub.items.add(shared);
        }
        if (hub.room) hub.roomBytes.addAndGet(length);
        hub.arrivals.incrementAndGet();
        hub.record(false, name, length);
        bytes(out, "application/json", "{\"ok\":true}".getBytes(StandardCharsets.UTF_8), false);
    }

    private void text(Map<String, String> h, InputStream in, OutputStream out) throws IOException {
        long length = length(h);
        if (length < 0 || length > MAX_TEXT) {
            error(out, "413 Payload Too Large");
            out.flush();
            drain(in, length);
            return;
        }
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        long stop = System.nanoTime() + 20_000_000_000L;
        while (body.size() < length) {
            if (System.nanoTime() > stop) throw new IOException("slow body");
            int n = in.read(buf, 0, (int) Math.min(buf.length, length - body.size()));
            if (n < 0) throw new IOException("cut off");
            body.write(buf, 0, n);
        }
        String message = new String(body.toByteArray(), StandardCharsets.UTF_8);
        hub.inTexts.add(message);
        if (hub.room) {
            hub.outTexts.add(message);
            while (hub.outTexts.size() > 50) hub.outTexts.remove(0);
        }
        hub.record(false, "Text message", length);
        while (hub.inTexts.size() > 50) hub.inTexts.remove(0);
        hub.arrivals.incrementAndGet();
        bytes(out, "application/json", "{\"ok\":true}".getBytes(StandardCharsets.UTF_8), false);
    }

    private static long length(Map<String, String> h) {
        try { return Long.parseLong(h.get("content-length")); }
        catch (RuntimeException e) { return -1; }
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        for (int c; (c = in.read()) >= 0; ) {
            if (c == '\n') return new String(b.toByteArray(), StandardCharsets.ISO_8859_1);
            if (c != '\r') b.write(c);
            if (b.size() > MAX_HEADER) throw new IOException("line too long");
        }
        return null;
    }

    static String encode(String s) {
        StringBuilder b = new StringBuilder();
        for (byte x : s.getBytes(StandardCharsets.UTF_8)) {
            int c = x & 255;
            if (c < 128 && (Character.isLetterOrDigit(c) || "-._".indexOf(c) >= 0)) b.append((char) c);
            else b.append('%').append(String.format("%02X", c));
        }
        return b.toString();
    }

    private static void header(OutputStream out, String status, String... lines) throws IOException {
        StringBuilder b = new StringBuilder("HTTP/1.1 ").append(status).append("\r\n");
        for (String l : lines) b.append(l).append("\r\n");
        b.append("Cache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\n")
         .append("Referrer-Policy: no-referrer\r\nConnection: close\r\n\r\n");
        out.write(b.toString().getBytes(StandardCharsets.ISO_8859_1));
    }

    private static void bytes(OutputStream out, String type, byte[] body, boolean head) throws IOException {
        header(out, "200 OK", "Content-Type: " + type, "Content-Length: " + body.length);
        if (!head) out.write(body);
    }

    private static void error(OutputStream out, String status) throws IOException {
        header(out, status, "Content-Length: 0");
    }
}
