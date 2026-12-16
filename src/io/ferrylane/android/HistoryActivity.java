package io.ferrylane.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;

public class HistoryActivity extends Activity {
    private Ui ui;
    private List<History.Entry> entries;

    @Override protected void onCreate(Bundle state) {
        Prefs prefs = new Prefs(this);
        Ui.theme(this, prefs);
        super.onCreate(state);
        ui = new Ui(this, prefs);
        build();
    }

    private void build() {
        entries = History.load(this);
        LinearLayout screen = ui.column();
        LinearLayout top = ui.row();
        top.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
        top.addView(ui.iconButton(R.drawable.ic_back, ui.fg, "Back", v -> finish()));
        top.addView(ui.text("History", 24, ui.fg, true), new LinearLayout.LayoutParams(0, -2, 1));
        if (!entries.isEmpty()) {
            TextView clear = ui.link("Clear", v -> new AlertDialog.Builder(this)
                    .setTitle("Clear history?")
                    .setMessage("Your files stay where they are.")
                    .setPositiveButton("Clear", (d, w) -> { History.clear(this); build(); })
                    .setNegativeButton("Cancel", null).show());
            top.addView(clear);
        }
        screen.addView(top);

        if (entries.isEmpty()) {
            TextView none = ui.text("Nothing yet.\nFiles you send and receive will show here.", 15, ui.dim, false);
            none.setGravity(Gravity.CENTER);
            screen.addView(none, new LinearLayout.LayoutParams(-1, 0, 1));
        } else {
            ListView list = new ListView(this);
            list.setDivider(null);
            list.setAdapter(new Rows());
            list.setOnItemClickListener((p, v, at, id) -> open(entries.get(at)));
            screen.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        setContentView(screen);
        ui.window(this, screen);
    }

    @Override protected void onResume() {
        super.onResume();
        List<History.Entry> now = History.load(this);
        if (now.size() != entries.size() || (!now.isEmpty() && now.get(0).time != entries.get(0).time)) build();
    }

    private void open(History.Entry e) {
        if (e.uri.isEmpty()) return;
        try {
            Uri uri = Uri.parse(e.uri);
            startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri, getContentResolver().getType(uri))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (RuntimeException gone) {
            Toast.makeText(this, "This file can no longer be opened", Toast.LENGTH_SHORT).show();
        }
    }

    private String day(long time) {
        if (DateUtils.isToday(time)) return "Today";
        if (DateUtils.isToday(time + DateUtils.DAY_IN_MILLIS)) return "Yesterday";
        return DateFormat.getMediumDateFormat(this).format(time);
    }

    private final class Rows extends BaseAdapter {
        @Override public int getCount() { return entries.size(); }
        @Override public Object getItem(int i) { return entries.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View reuse, ViewGroup parent) {
            History.Entry e = entries.get(i);
            LinearLayout box = ui.column();
            box.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(8));
            String day = day(e.time);
            if (i == 0 || !day.equals(day(entries.get(i - 1).time))) {
                TextView head = ui.text(day, 13, ui.ink, true);
                head.setPadding(ui.dp(8), ui.dp(12), 0, ui.dp(8));
                box.addView(head);
            }
            LinearLayout row = ui.row();
            row.setBackground(ui.round(ui.card, 18));
            row.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
            TextView arrow = ui.text(e.sent ? "↑" : "↓", 18, android.graphics.Color.WHITE, true);
            arrow.setGravity(Gravity.CENTER);
            arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            arrow.setBackground(ui.round(e.sent ? ui.accent : ui.good, 18));
            row.addView(arrow, new LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)));
            LinearLayout words = ui.column();
            words.setPadding(ui.dp(12), 0, 0, 0);
            TextView name = ui.text(e.name, 15, ui.fg, false);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            words.addView(name);
            words.addView(ui.text((e.sent ? "Sent" : "Received") + " · "
                    + Formatter.formatShortFileSize(HistoryActivity.this, e.size) + " · "
                    + DateFormat.getTimeFormat(HistoryActivity.this).format(e.time)
                    + (e.uri.isEmpty() ? "" : " · tap to open"), 12, ui.dim, false));
            row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
            box.addView(row);
            return box;
        }
    }
}
