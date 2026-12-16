package io.ferrylane.android;

import android.content.Context;
import android.net.Uri;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class History {
    static final int KEEP = 500;

    static final class Entry {
        long time, size;
        boolean sent;
        String name, uri;
    }

    private static File file(Context c) { return new File(c.getFilesDir(), "history.tsv"); }

    static synchronized void add(Context c, boolean sent, String name, long size) {
        Uri saved = sent ? null : DownloadsSink.SAVED.get(name);
        String line = System.currentTimeMillis() + "\t" + (sent ? 1 : 0) + "\t" + size + "\t"
                + name.replaceAll("[\\t\\r\\n]", " ") + "\t" + (saved == null ? "" : saved.toString()) + "\n";
        try {
            File f = file(c);
            Files.write(f.toPath(), line.getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            if (f.length() > KEEP * 400L) trim(f);
        } catch (IOException ignored) {}
    }

    private static void trim(File f) throws IOException {
        List<String> all = lines(f);
        File next = new File(f.getPath() + ".new");
        Files.write(next.toPath(), all.subList(Math.max(0, all.size() - KEEP), all.size()), StandardCharsets.UTF_8);
        if (!next.renameTo(f)) next.delete();
    }

    private static List<String> lines(File f) throws IOException {
        return java.util.Arrays.asList(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).split("\n"));
    }

    static synchronized List<Entry> load(Context c) {
        List<Entry> out = new ArrayList<>();
        try {
            for (String line : lines(file(c))) {
                String[] p = line.split("\t", -1);
                if (p.length < 5) continue;
                try {
                    Entry e = new Entry();
                    e.time = Long.parseLong(p[0]);
                    e.sent = p[1].equals("1");
                    e.size = Long.parseLong(p[2]);
                    e.name = p[3];
                    e.uri = p[4];
                    out.add(e);
                } catch (NumberFormatException damaged) {}
            }
        } catch (IOException none) {}
        Collections.reverse(out);
        return out.size() > KEEP ? new ArrayList<>(out.subList(0, KEEP)) : out;
    }

    static synchronized void clear(Context c) { file(c).delete(); }
}
