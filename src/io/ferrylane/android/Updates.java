package io.ferrylane.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

final class Updates {
    static final String SITE = "https://nanumanojbhat.github.io/Ferrylane/";
    private static final long DAY = 24 * 60 * 60 * 1000L;

    static void daily(Activity a, Prefs prefs) {
        if (!prefs.autoUpdate() || System.currentTimeMillis() - prefs.lastCheck() < DAY) return;
        check(a, prefs, false);
    }

    static void check(Activity a, Prefs prefs, boolean asked) {
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            JSONObject latest = null;
            try {
                latest = new JSONObject(read(SITE + "version.json"));
                prefs.checked(System.currentTimeMillis());
            } catch (Exception offline) {
            }
            JSONObject found = latest;
            main.post(() -> show(a, found, asked));
        }, "ferrylane-update").start();
    }

    private static void show(Activity a, JSONObject latest, boolean asked) {
        if (a.isFinishing() || a.isDestroyed()) return;
        try {
            long mine = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).getLongVersionCode();
            if (latest != null && latest.getLong("versionCode") > mine) {
                String link = latest.optString("url", SITE + "Ferrylane.apk");
                if (!link.startsWith(SITE)) link = SITE + "Ferrylane.apk";
                String hash = latest.optString("sha256", "");
                String shown = hash.matches("[0-9a-f]{64}") ? "\nSHA-256 starts " + hash.substring(0, 8) : "";
                final String target = link;
                new AlertDialog.Builder(a).setTitle("Version " + latest.getString("versionName") + " is out")
                        .setMessage(latest.optString("notes", "") + "\n\nDownload it, then open the file to install." + shown)
                        .setPositiveButton("Download", (d, w) -> open(a, target))
                        .setNegativeButton("Later", null).show();
                return;
            }
        } catch (Exception broken) {
            latest = null;
        }
        if (asked) {
            Toast.makeText(a, latest == null ? "Could not check. Are you online?" : "You have the latest version",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private static void open(Activity a, String target) {
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(target)));
        } catch (RuntimeException noBrowser) {
            Toast.makeText(a, "No browser found", Toast.LENGTH_SHORT).show();
        }
    }

    private static String read(String address) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setUseCaches(false);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            for (int n; (n = in.read(buf)) >= 0 && out.size() < 16_384; ) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            c.disconnect();
        }
    }
}
