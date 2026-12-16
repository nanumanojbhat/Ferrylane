package io.ferrylane.core;

import java.text.Normalizer;
import java.util.HashSet;
import java.util.Set;

public final class Names {
    private Names() {}

    public static String safe(String raw) {
        if (raw == null) return "file";
        String s = Normalizer.normalize(raw, Normalizer.Form.NFC);
        s = s.substring(Math.max(s.lastIndexOf('/'), s.lastIndexOf('\\')) + 1);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); ) {
            int c = s.codePointAt(i);
            i += Character.charCount(c);
            if (c < 32 || c == 127 || "\"*:<>?|".indexOf(c) >= 0 || (c >= 0x202A && c <= 0x202E)) c = '_';
            b.appendCodePoint(c);
        }
        s = b.toString().trim();
        while (s.startsWith(".")) s = s.substring(1);
        if (s.length() > 120) {
            int dot = s.lastIndexOf('.');
            String ext = dot >= 0 && s.length() - dot <= 12 ? s.substring(dot) : "";
            int cut = 120 - ext.length();
            if (Character.isHighSurrogate(s.charAt(cut - 1))) cut--;
            s = s.substring(0, cut) + ext;
        }
        while (s.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 200) {
            int dot = s.lastIndexOf('.');
            if (dot <= 0 || s.length() - dot > 12) dot = s.length();
            s = s.substring(0, s.offsetByCodePoints(dot, -1)) + s.substring(dot);
        }
        return s.isEmpty() ? "file" : s;
    }

    public static String safePath(String path) {
        StringBuilder b = new StringBuilder();
        for (String part : path.split("/")) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) continue;
            if (b.length() > 0) b.append('/');
            b.append(safe(part));
        }
        return b.length() == 0 ? "file" : b.toString();
    }

    public static String unique(String path, Set<String> used) {
        String candidate = path;
        int slash = path.lastIndexOf('/');
        int dot = path.lastIndexOf('.');
        if (dot <= slash + 1) dot = path.length();
        for (int n = 2; !used.add(candidate.toLowerCase(java.util.Locale.ROOT)); n++) {
            candidate = path.substring(0, dot) + " (" + n + ")" + path.substring(dot);
        }
        return candidate;
    }

    public static Set<String> newSet() { return new HashSet<>(); }
}
