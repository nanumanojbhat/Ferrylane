package io.ferrylane.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;

final class Prefs {
    static final String[] THEMES = {"System", "Light", "Dark", "Pure black"};
    static final String[] ACCENT_NAMES = {"Indigo", "Ocean", "Emerald", "Coral", "Rose", "Amber"};
    static final int[] ACCENTS = {0xFF5B5BD6, 0xFF0972AF, 0xFF0D7F5E, 0xFFBE4924, 0xFFC73866, 0xFF9C5D00};
    static final int[] IDLE_MINUTES = {0, 5, 15, 30};

    private final SharedPreferences p;
    private final Context context;

    Prefs(Context c) {
        context = c;
        p = c.getSharedPreferences("ferrylane", Context.MODE_PRIVATE);
    }

    String name() {
        String n = p.getString("name", "");
        return n.isEmpty() ? Build.MODEL : n;
    }

    int theme() { return p.getInt("theme", 0); }
    int accentIndex() { return Math.floorMod(p.getInt("accent", 0), ACCENTS.length); }
    int accent() { return ACCENTS[accentIndex()]; }
    int idleMinutes() { return p.getInt("idle", 15); }
    boolean askedPermissions() { return p.getBoolean("asked", false); }
    boolean seenHelp() { return p.getBoolean("help", false); }
    boolean sounds() { return p.getBoolean("sounds", true); }
    boolean haptics() { return p.getBoolean("haptics", true); }
    boolean receive() { return p.getBoolean("receive", true); }
    boolean secure() { return p.getBoolean("secure", false); }
    boolean keepScreenOn() { return p.getBoolean("screen", true); }
    boolean clearOnStop() { return p.getBoolean("clear", false); }

    boolean autoUpdate() { return p.getBoolean("updates", true); }
    long lastCheck() { return p.getLong("checked", 0); }
    void checked(long when) { p.edit().putLong("checked", when).apply(); }

    boolean keepLink() { return p.getBoolean("keep", false); }
    String token() { return p.getString("token", ""); }
    void forgetLink() { p.edit().remove("token").apply(); }

    void keepLink(boolean on, String current) {
        SharedPreferences.Editor e = p.edit().putBoolean("keep", on);
        if (on && current != null) e.putString("token", current); else e.remove("token");
        e.apply();
    }

    void set(String key, boolean v) { p.edit().putBoolean(key, v).apply(); }
    void set(String key, int v) { p.edit().putInt(key, v).apply(); }
    void set(String key, String v) { p.edit().putString(key, v).apply(); }
    void reset() { p.edit().clear().apply(); }

    boolean dark() {
        if (theme() == 0) {
            return (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
        }
        return theme() >= 2;
    }
}
