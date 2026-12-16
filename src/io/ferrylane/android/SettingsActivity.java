package io.ferrylane.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.nfc.NfcAdapter;
import android.os.Bundle;
import android.graphics.drawable.InsetDrawable;
import android.provider.Settings;
import android.text.InputFilter;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class SettingsActivity extends Activity {
    private Prefs prefs;
    private Ui ui;
    private Feedback feedback;
    private LinearLayout page;
    private boolean left;

    @Override protected void onCreate(Bundle state) {
        prefs = new Prefs(this);
        Ui.theme(this, prefs);
        super.onCreate(state);
        ui = new Ui(this, prefs);
        feedback = new Feedback(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setId(android.R.id.list);
        page = ui.column();
        page.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(24));
        scroll.addView(page);
        setContentView(scroll);
        ui.window(this, scroll);
        build();
    }

    @Override protected void onPause() {
        super.onPause();
        left = true;
    }

    @Override protected void onResume() {
        super.onResume();
        if (left) build();
    }

    private void build() {
        page.removeAllViews();
        LinearLayout top = ui.row();
        top.addView(ui.iconButton(R.drawable.ic_back, ui.fg, "Back", v -> finish()));
        top.addView(ui.text("Settings", 24, ui.fg, true));
        page.addView(top);

        LinearLayout you = section("You");
        item(you, "Name shown on the iPhone", prefs.name(), v -> rename());

        LinearLayout look = section("Appearance");
        item(look, "Theme", Prefs.THEMES[prefs.theme()], v -> choose("Theme", Prefs.THEMES, prefs.theme(),
                i -> { prefs.set("theme", i); recreate(); }));
        TextView label = ui.text("Accent colour: " + Prefs.ACCENT_NAMES[prefs.accentIndex()], 16, ui.fg, false);
        label.setPadding(0, ui.dp(10), 0, ui.dp(8));
        look.addView(label);
        LinearLayout dots = ui.row();
        for (int i = 0; i < Prefs.ACCENTS.length; i++) {
            final int n = i;
            TextView dot = ui.text(n == prefs.accentIndex() ? "✓" : "", 18, Color.WHITE, true);
            dot.setGravity(Gravity.CENTER);
            dot.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
            dot.setBackground(new InsetDrawable(ui.press(Prefs.ACCENTS[i], 22), ui.dp(6)));
            dot.setPadding(0, 0, 0, 0);
            dot.setSelected(n == prefs.accentIndex());
            Ui.asButton(dot);
            dot.setContentDescription(Prefs.ACCENT_NAMES[i]);
            dot.setOnClickListener(v -> {
                prefs.set("accent", n);
                feedback.play(Feedback.Cue.ADD);
                recreate();
            });
            LinearLayout cell = ui.row();
            cell.setGravity(Gravity.CENTER);
            cell.addView(dot, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
            dots.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
        }
        look.addView(dots);

        LinearLayout feel = section("Sound and touch");
        toggle(feel, "Sounds", "Short chimes. Muted when the phone is on silent.", "sounds", prefs.sounds());
        toggle(feel, "Haptics", "Taps and buzzes that match each event.", "haptics", prefs.haptics());

        LinearLayout share = section("Sharing");
        toggle(share, "Receive from iPhone", "Allow files and text to come back.", "receive", prefs.receive());
        toggle(share, "Keep screen on", "While a session is open on this screen.", "screen", prefs.keepScreenOn());
        toggle(share, "Clear list after stopping", "Start fresh each time.", "clear", prefs.clearOnStop());
        String[] idle = {"Never", "After 5 minutes", "After 15 minutes", "After 30 minutes"};
        int at = 0;
        for (int i = 0; i < Prefs.IDLE_MINUTES.length; i++) if (Prefs.IDLE_MINUTES[i] == prefs.idleMinutes()) at = i;
        final int current = at;
        item(share, "Stop when idle", idle[at], v -> choose("Stop when idle", idle, current,
                i -> { prefs.set("idle", Prefs.IDLE_MINUTES[i]); build(); }));

        item(share, "History", "What you sent and received",
                v -> startActivity(new Intent(this, HistoryActivity.class)));

        LinearLayout safe = section("Security");
        item(safe, "Reset saved link", "Old bookmarks stop working from the next session", v ->
                new AlertDialog.Builder(this).setTitle("Reset saved link?")
                        .setMessage("Old bookmarks stop working from the next session.")
                        .setPositiveButton("Reset", (d, w) -> {
                            prefs.forgetLink();
                            Toast.makeText(this, "Saved link reset", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("Cancel", null).show());
        toggle(safe, "HTTPS", "Encrypts the transfer and adds a Save to Photos button. "
                + "The iPhone shows a certificate warning first. Applies to the next session.", "secure", prefs.secure());

        LinearLayout sys = section("Phone");
        NfcAdapter nfc = NfcAdapter.getDefaultAdapter(this);
        item(sys, "Tap to share (NFC)", nfc == null ? "Not available on this phone" : nfc.isEnabled() ? "On" : "Off, tap to turn on",
                v -> open(new Intent(Settings.ACTION_NFC_SETTINGS)));
        item(sys, "App permissions", "Nearby devices, local network, notifications",
                v -> open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", getPackageName(), null))));
        item(sys, "Reset all settings", "Back to defaults", v -> new AlertDialog.Builder(this)
                .setTitle("Reset all settings?")
                .setPositiveButton("Reset", (d, w) -> { prefs.reset(); recreate(); })
                .setNegativeButton("Cancel", null).show());

        LinearLayout updates = section("Updates");
        toggle(updates, "Check automatically", "Once a day, when the app opens.", "updates", prefs.autoUpdate());
        item(updates, "Check for updates", "Installed: " + version(), v -> Updates.check(this, prefs, true));

        LinearLayout legal = section("About");
        item(legal, "Legal", "Terms, privacy and licences", v -> startActivity(new Intent(this, LegalActivity.class)));

        LinearLayout about = section("How it works");
        about.addView(ui.text("1. Add files.\n2. Choose this Wi-Fi, or Hotspot when there is none.\n"
                + "3. Point the iPhone Camera at the code.\n\nThe iPhone needs no app.\n\n"
                + "To keep Ferrylane first when sharing: tap Share in any app, press and hold Ferrylane, "
                + "then tap Pin, if your phone offers it.\n\n"
                + "Ferrylane " + version() + ". Crafted by Manoj Bhat. QR codes by ZXing (Apache 2.0).", 14, ui.dim, false));
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    private LinearLayout section(String title) {
        TextView t = ui.text(title.toUpperCase(java.util.Locale.ROOT), 12, ui.ink, true);
        t.setPadding(ui.dp(8), ui.dp(12), 0, ui.dp(8));
        page.addView(t);
        return ui.card(page);
    }

    private void item(LinearLayout into, String title, String value, View.OnClickListener click) {
        LinearLayout l = ui.column();
        l.setPadding(0, ui.dp(10), 0, ui.dp(10));
        l.setBackground(ui.press(Color.TRANSPARENT, 12));
        l.addView(ui.text(title, 16, ui.fg, false));
        l.addView(ui.text(value, 13, ui.dim, false));
        l.setOnClickListener(click);
        Ui.asButton(l);
        into.addView(l);
    }

    private void toggle(LinearLayout into, String title, String help, String key, boolean on) {
        Switch s = new Switch(this);
        s.setChecked(on);
        s.setText(title);
        s.setTextSize(16);
        s.setTextColor(ui.fg);
        int[][] states = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(states, new int[]{ui.accent, ui.dim}));
        s.setTrackTintList(new ColorStateList(states, new int[]{ui.accent, ui.dim}));
        s.setPadding(0, ui.dp(10), 0, 0);
        s.setMinHeight(ui.dp(48));
        s.setOnCheckedChangeListener((b, value) -> {
            prefs.set(key, value);
            TransferService.HUB.allowReceive = prefs.receive();
            feedback.play(value && key.equals("sounds") ? Feedback.Cue.ADD : Feedback.Cue.TAP);
        });
        into.addView(s, new LinearLayout.LayoutParams(-1, -2));
        TextView h = ui.text(help, 13, ui.dim, false);
        h.setPadding(0, 0, ui.dp(56), ui.dp(6));
        into.addView(h);
    }

    private interface Chosen { void pick(int index); }

    private void choose(String title, String[] options, int current, Chosen chosen) {
        new AlertDialog.Builder(this).setTitle(title)
                .setSingleChoiceItems(options, current, (d, i) -> { d.dismiss(); chosen.pick(i); })
                .show();
    }

    private void rename() {
        EditText input = new EditText(this);
        input.setText(prefs.name());
        input.setSingleLine(true);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        input.setHint("Leave empty to use the phone model");
        new AlertDialog.Builder(this).setTitle("Name shown on the iPhone").setView(ui.padded(input))
                .setPositiveButton("Save", (d, w) -> {
                    String n = input.getText().toString().trim();
                    prefs.set("name", n.length() > 40 ? n.substring(0, 40) : n);
                    TransferService.HUB.deviceName = prefs.name();
                    build();
                }).setNegativeButton("Cancel", null).show();
    }

    private void open(Intent i) {
        try { startActivity(i); } catch (RuntimeException ignored) {
        }
    }
}
