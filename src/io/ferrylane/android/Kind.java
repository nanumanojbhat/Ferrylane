package io.ferrylane.android;

import io.ferrylane.core.Item;
import java.util.Locale;

enum Kind {
    PHOTO("Photos", 0xFF5B5BD6), VIDEO("Videos", 0xFFE0654A), AUDIO("Audio", 0xFF9B59D0),
    DOC("Documents", 0xFF2F8FD0), ARCHIVE("Archives", 0xFFC98A12), APP("Apps", 0xFF22A06B),
    OTHER("Other", 0xFF7A7A88);

    final String label;
    final int color;

    Kind(String label, int color) {
        this.label = label;
        this.color = color;
    }

    static String extension(Item i) {
        String n = i.name();
        int dot = n.lastIndexOf('.');
        String e = dot < 0 || n.length() - dot > 6 ? "" : n.substring(dot + 1);
        return e.toUpperCase(Locale.ROOT);
    }

    static Kind of(Item i) {
        String m = i.mime, e = extension(i);
        if (m.startsWith("image/")) return PHOTO;
        if (m.startsWith("video/")) return VIDEO;
        if (m.startsWith("audio/")) return AUDIO;
        if (e.equals("APK") || e.equals("IPA") || e.equals("DMG") || e.equals("EXE")) return APP;
        if (e.equals("ZIP") || e.equals("7Z") || e.equals("RAR") || e.equals("GZ") || e.equals("TAR")) return ARCHIVE;
        if (m.startsWith("text/") || m.equals("application/pdf") || m.contains("document") || m.contains("sheet")
                || m.contains("presentation") || m.contains("msword") || m.contains("ms-excel")) return DOC;
        return OTHER;
    }
}
