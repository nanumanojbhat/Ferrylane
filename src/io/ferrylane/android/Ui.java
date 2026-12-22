package io.ferrylane.android;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    final Context c;
    final boolean dark;
    final int bg, card, fg, dim, line, accent, accentSoft, ink, good = 0xFF22A06B;

    Ui(Activity a, Prefs p) {
        c = a;
        dark = p.dark();
        accent = p.accent();
        bg = p.theme() == 3 ? Color.BLACK : dark ? 0xFF0F0F14 : 0xFFF4F4F8;
        card = p.theme() == 3 ? 0xFF121216 : dark ? 0xFF1B1B22 : Color.WHITE;
        fg = dark ? 0xFFF3F3F7 : 0xFF15151A;
        dim = dark ? 0xFF9D9DA8 : 0xFF65656F;
        line = dark ? 0x22FFFFFF : 0x14000000;
        accentSoft = (accent & 0x00FFFFFF) | (dark ? 0x3A000000 : 0x1C000000);
        ink = blend(accent, dark ? 255 : 0, dark ? .45f : .2f);
    }

    private static int blend(int color, int to, float k) {
        return Color.rgb((int) (Color.red(color) + (to - Color.red(color)) * k),
                (int) (Color.green(color) + (to - Color.green(color)) * k),
                (int) (Color.blue(color) + (to - Color.blue(color)) * k));
    }

    static void theme(Activity a, Prefs p) {
        a.setTheme(p.dark() ? android.R.style.Theme_DeviceDefault_NoActionBar
                : android.R.style.Theme_DeviceDefault_Light_NoActionBar);
    }

    void window(Activity a, View root) {
        a.getWindow().getDecorView().setBackgroundColor(bg);
        WindowInsetsController w = a.getWindow().getInsetsController();
        if (w != null) {
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            w.setSystemBarsAppearance(dark ? 0 : light, light);
        }
        int left = root.getPaddingLeft(), top = root.getPaddingTop(),
                right = root.getPaddingRight(), bottom = root.getPaddingBottom();
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime()
                    | WindowInsets.Type.displayCutout());
            v.setPadding(left + i.left, top + i.top, right + i.right, bottom + i.bottom);
            return WindowInsets.CONSUMED;
        });
    }

    int dp(float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    GradientDrawable round(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    Drawable press(int color, float radius) {
        GradientDrawable d = round(color, radius);
        return new RippleDrawable(ColorStateList.valueOf(dark ? 0x33FFFFFF : 0x22000000), d, round(Color.WHITE, radius));
    }

    boolean bigText() {
        Configuration now = c.getResources().getConfiguration();
        return now.fontScale * 360 / now.screenWidthDp > 1.35f;
    }

    static void asButton(View v) {
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });
    }

    TextView link(String label, View.OnClickListener click) {
        TextView t = text(label, 14, ink, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(12), dp(8), dp(8), dp(8));
        t.setMinHeight(dp(48));
        t.setMinWidth(dp(48));
        t.setOnClickListener(click);
        asButton(t);
        return t;
    }

    View padded(View field) {
        FrameLayout box = new FrameLayout(c);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        box.addView(field);
        return box;
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    LinearLayout card(LinearLayout into) {
        LinearLayout l = column();
        l.setBackground(round(card, 24));
        l.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dp(12);
        into.addView(l, p);
        return l;
    }

    TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return t;
    }

    ImageView icon(int res, int color) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(color));
        return v;
    }

    ImageView iconButton(int res, int color, String label, View.OnClickListener click) {
        ImageView v = icon(res, color);
        v.setPadding(dp(12), dp(12), dp(12), dp(12));
        v.setBackground(press(Color.TRANSPARENT, 24));
        v.setContentDescription(label);
        v.setOnClickListener(click);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        asButton(v);
        return v;
    }

    LinearLayout button(String label, int res, boolean filled, View.OnClickListener click) {
        int color = filled ? Color.WHITE : ink;
        LinearLayout b = row();
        b.setGravity(Gravity.CENTER);
        b.setBackground(press(filled ? accent : accentSoft, 28));
        b.setPadding(dp(14), dp(14), dp(14), dp(14));
        b.setMinimumHeight(dp(52));
        if (res != 0) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(20), dp(20));
            p.rightMargin = dp(8);
            b.addView(icon(res, color), p);
        }
        TextView words = text(label, 15, color, true);
        words.setGravity(Gravity.CENTER);
        b.addView(words);
        b.setOnClickListener(click);
        b.setContentDescription(label);
        b.setFocusable(true);
        asButton(b);
        return b;
    }

    LinearLayout card(String title, String sub, int res, boolean filled, View.OnClickListener click) {
        int main = filled ? Color.WHITE : fg, quiet = filled ? 0xCCFFFFFF : dim;
        LinearLayout b = row();
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setBackground(press(filled ? accent : accentSoft, 24));
        b.setPadding(dp(16), dp(14), dp(16), dp(14));
        b.setMinimumHeight(dp(68));
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(26), dp(26));
        ip.rightMargin = dp(14);
        b.addView(icon(res, main), ip);
        LinearLayout words = column();
        words.addView(text(title, 16, main, true));
        words.addView(text(sub, 13, quiet, false));
        b.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        b.setOnClickListener(click);
        b.setContentDescription(title + ". " + sub);
        b.setFocusable(true);
        asButton(b);
        return b;
    }

    LinearLayout tile(String label, int res, View.OnClickListener click) {
        LinearLayout t = column();
        t.setGravity(Gravity.CENTER);
        t.setBackground(press(card, 20));
        t.setPadding(0, dp(14), 0, dp(12));
        t.addView(icon(res, ink), new LinearLayout.LayoutParams(dp(26), dp(26)));
        TextView n = text(label, 12, fg, false);
        n.setPadding(0, dp(6), 0, 0);
        n.setGravity(Gravity.CENTER);
        t.addView(n);
        t.setOnClickListener(click);
        t.setContentDescription("Add " + label);
        t.setFocusable(true);
        asButton(t);
        return t;
    }
}
