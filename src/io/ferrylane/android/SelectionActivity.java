package io.ferrylane.android;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.InsetDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.ferrylane.core.Item;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class SelectionActivity extends Activity {
    private static final String[] SORTS = {"Added", "Largest", "Name"};

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Set<Integer> picked = new HashSet<>();
    private final List<Item> shown = new ArrayList<>();
    private Ui ui;
    private Feedback feedback;
    private Kind filter;
    private int sort, lastCount = -1;
    private TextView title, subtitle, sortButton, selectButton;
    private LinearLayout tools, chips, bar;
    private GridView grid;

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return shown.get(i).id; }
        @Override public boolean hasStableIds() { return true; }
        @Override public View getView(int i, View recycled, ViewGroup parent) {
            TileView tile = recycled instanceof TileView ? (TileView) recycled
                    : new TileView(SelectionActivity.this, ui.accent);
            Item item = shown.get(i);
            tile.bind(item, picked.contains(item.id), null);
            tile.setOnClickListener(v -> {
                if (!picked.remove(item.id)) picked.add(item.id);
                feedback.play(Feedback.Cue.TAP);
                tile.bind(item, picked.contains(item.id), null);
                header();
            });
            return tile;
        }
    };

    @Override protected void onCreate(Bundle state) {
        Prefs prefs = new Prefs(this);
        Ui.theme(this, prefs);
        super.onCreate(state);
        ui = new Ui(this, prefs);
        feedback = new Feedback(this);
        if (state != null) {
            sort = state.getInt("sort");
            int k = state.getInt("filter", -1);
            filter = k < 0 ? null : Kind.values()[k];
            int[] ids = state.getIntArray("picked");
            if (ids != null) for (int id : ids) picked.add(id);
        }

        LinearLayout screen = ui.column();
        screen.setPadding(ui.dp(12), ui.dp(4), ui.dp(12), 0);
        LinearLayout top = ui.row();
        top.addView(ui.iconButton(R.drawable.ic_back, ui.fg, "Back", v -> finish()));
        LinearLayout words = ui.column();
        title = ui.text("", 22, ui.fg, true);
        subtitle = ui.text("", 13, ui.dim, false);
        words.addView(title);
        words.addView(subtitle);
        top.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        selectButton = ui.link("Select all", v -> {
            boolean all = !shown.isEmpty() && shown.stream().allMatch(i -> picked.contains(i.id));
            for (Item i : shown) if (all) picked.remove(i.id); else picked.add(i.id);
            feedback.play(Feedback.Cue.TAP);
            adapter.notifyDataSetChanged();
            header();
        });
        top.addView(selectButton);
        screen.addView(top);

        tools = ui.row();
        chips = ui.row();
        HorizontalScrollView strip = new HorizontalScrollView(this);
        strip.setHorizontalScrollBarEnabled(false);
        strip.setHorizontalFadingEdgeEnabled(true);
        strip.setFadingEdgeLength(ui.dp(24));
        strip.addView(chips);
        tools.addView(strip, new LinearLayout.LayoutParams(0, -2, 1));
        sortButton = ui.link("", v -> {
            sort = (sort + 1) % SORTS.length;
            feedback.play(Feedback.Cue.TAP);
            reload();
        });
        tools.addView(sortButton);
        screen.addView(tools);

        grid = new GridView(this);
        grid.setId(android.R.id.list);
        grid.setNumColumns(Math.max(3, getResources().getConfiguration().screenWidthDp / 120));
        grid.setHorizontalSpacing(ui.dp(6));
        grid.setVerticalSpacing(ui.dp(6));
        grid.setSelector(android.R.color.transparent);
        grid.setClipToPadding(false);
        grid.setPadding(0, ui.dp(6), 0, ui.dp(12));
        grid.setAdapter(adapter);
        screen.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView none = ui.text("No files in the list.\nGo back to add some.", 15, ui.dim, false);
        none.setGravity(Gravity.CENTER);
        screen.addView(none, new LinearLayout.LayoutParams(-1, 0, 1));
        grid.setEmptyView(none);

        bar = ui.column();
        bar.setPadding(0, ui.dp(8), 0, ui.dp(12));
        screen.addView(bar);
        setContentView(screen);
        ui.window(this, screen);
        reload();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("sort", sort);
        out.putInt("filter", filter == null ? -1 : filter.ordinal());
        out.putIntArray("picked", picked.stream().mapToInt(Integer::intValue).toArray());
    }

    @Override protected void onResume() { super.onResume(); main.post(watch); }
    @Override protected void onPause() { super.onPause(); main.removeCallbacks(watch); }

    private final Runnable watch = new Runnable() {
        @Override public void run() {
            if (TransferService.HUB.items.size() != lastCount) reload();
            for (int i = 0; i < grid.getChildCount(); i++) {
                if (grid.getChildAt(i) instanceof TileView) ((TileView) grid.getChildAt(i)).tick();
            }
            main.postDelayed(this, 500);
        }
    };

    private void reload() {
        List<Item> all = TransferService.HUB.snapshot();
        lastCount = all.size();
        Set<Integer> alive = new HashSet<>();
        int[] counts = new int[Kind.values().length];
        for (Item i : all) { alive.add(i.id); counts[Kind.of(i).ordinal()]++; }
        picked.retainAll(alive);
        if (filter != null && counts[filter.ordinal()] == 0) filter = null;

        shown.clear();
        for (Item i : all) if (filter == null || Kind.of(i) == filter) shown.add(i);
        if (sort == 1) shown.sort(Comparator.comparingLong((Item i) -> i.size).reversed());
        if (sort == 2) shown.sort(Comparator.comparing(Item::name, String.CASE_INSENSITIVE_ORDER));

        chips.removeAllViews();
        chip("All " + all.size(), null);
        for (Kind k : Kind.values()) if (counts[k.ordinal()] > 0) chip(k.label + " " + counts[k.ordinal()], k);
        sortButton.setText("↕ " + SORTS[sort]);
        sortButton.setContentDescription("Sort by " + SORTS[sort]);
        adapter.notifyDataSetChanged();
        header();
    }

    private void chip(String label, Kind kind) {
        boolean on = filter == kind;
        TextView t = ui.text(label, 13, on ? Color.WHITE : ui.fg, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(ui.dp(48));
        t.setBackground(new InsetDrawable(ui.press(on ? ui.accent : ui.card, 20), 0, ui.dp(5), 0, ui.dp(5)));
        t.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));
        t.setSelected(on);
        Ui.asButton(t);
        t.setOnClickListener(v -> {
            filter = kind;
            feedback.play(Feedback.Cue.TAP);
            reload();
            grid.setSelection(0);
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.rightMargin = ui.dp(6);
        chips.addView(t, p);
    }

    private void header() {
        List<Item> all = TransferService.HUB.snapshot();
        long total = 0, chosen = 0;
        for (Item i : all) {
            total += Math.max(0, i.size);
            if (picked.contains(i.id)) chosen += Math.max(0, i.size);
        }
        title.setText(picked.isEmpty() ? all.size() + (all.size() == 1 ? " file" : " files") : picked.size() + " selected");
        subtitle.setText(Formatter.formatFileSize(this, picked.isEmpty() ? total : chosen)
                + (picked.isEmpty() && !all.isEmpty() ? " · tap to select" : ""));
        tools.setVisibility(all.isEmpty() ? View.GONE : View.VISIBLE);
        selectButton.setText(!shown.isEmpty() && shown.stream().allMatch(i -> picked.contains(i.id))
                ? "Select none" : "Select all");
        selectButton.setVisibility(all.isEmpty() ? View.GONE : View.VISIBLE);
        bar.removeAllViews();
        if (all.isEmpty() || picked.isEmpty()) {
            bar.addView(ui.button(all.isEmpty() ? "Add files" : "Done", 0, true, v -> finish()));
        } else {
            bar.addView(ui.button("Remove " + picked.size() + " from list", R.drawable.ic_close, true, v -> {
                TransferService.HUB.items.removeIf(i -> picked.contains(i.id));
                picked.clear();
                feedback.play(Feedback.Cue.STOP);
                reload();
            }));
        }
    }
}
