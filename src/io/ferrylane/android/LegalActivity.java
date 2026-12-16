package io.ferrylane.android;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public class LegalActivity extends Activity {
    private Ui ui;
    private boolean expanded;

    @Override protected void onCreate(Bundle state) {
        Prefs prefs = new Prefs(this);
        Ui.theme(this, prefs);
        super.onCreate(state);
        ui = new Ui(this, prefs);

        ScrollView scroll = new ScrollView(this);
        scroll.setId(android.R.id.list);
        LinearLayout page = ui.column();
        page.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(24));
        scroll.addView(page);

        LinearLayout top = ui.row();
        top.addView(ui.iconButton(R.drawable.ic_back, ui.fg, "Back", v -> finish()));
        top.addView(ui.text("Legal", 24, ui.fg, true));
        top.setPadding(0, 0, 0, ui.dp(8));
        page.addView(top);

        for (String block : read("legal.txt").split("## ")) {
            if (block.trim().isEmpty()) continue;
            String[] lines = block.trim().split("\n");
            LinearLayout card = ui.card(page);
            card.addView(ui.text(lines[0], 16, ui.ink, true));
            for (int i = 1; i < lines.length; i++) card.addView(paragraph(lines[i], 14));
        }

        LinearLayout full = ui.card(page);
        TextView title = ui.text("Full licence text  +", 16, ui.ink, true);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setMinHeight(ui.dp(48));
        Ui.asButton(title);
        full.addView(title);
        title.setOnClickListener(v -> {
            title.setOnClickListener(null);
            title.setClickable(false);
            title.setText("Full licence text");
            full.addView(paragraph(read("licence-apache.txt"), 11));
            expanded = true;
        });
        if (state != null && state.getBoolean("expanded")) title.performClick();

        setContentView(scroll);
        ui.window(this, scroll);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("expanded", expanded);
    }

    private TextView paragraph(String s, float size) {
        TextView t = ui.text(s, size, ui.fg, false);
        t.setPadding(0, ui.dp(8), 0, 0);
        t.setLineSpacing(0, 1.15f);
        t.setTextIsSelectable(true);
        return t;
    }

    private String read(String name) {
        try (InputStream in = getAssets().open(name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }
}
