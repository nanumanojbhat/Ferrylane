package io.ferrylane.android;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.view.WindowManager;
import io.ferrylane.core.Hub;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.text.format.Formatter;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.HorizontalScrollView;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.content.res.ColorStateList;
import android.widget.TextView;
import android.widget.Toast;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import io.ferrylane.core.Item;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {
    private static final int PICK_FILES = 1, PICK_FOLDER = 2, PICK_PHOTOS = 3;
    private static final int MAX_FOLDER_FILES = 5000, MOSAIC = 8;
    private static final int CONFIRM_CLEAR = 5;
    static final String SHORTCUT = "send", SHARE_CATEGORY = "io.ferrylane.android.category.SHARE";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService reader = Executors.newSingleThreadExecutor();
    private Prefs prefs;
    private Ui ui;
    private Feedback feedback;
    private String look;

    private RadarView radar;
    private View qrNext;
    private TextView qrBack, qrFix, headline, subline, statSpeed, statSent, statReceived, qrHint, linkView;
    private LinearLayout hero, linkButtons, session, stats, tabs, tabJoin, tabOpen, files, inbox, actions;
    private ImageView qrView;
    private LinearLayout keepBox;
    private Switch keepSwitch;
    private Switch roomSwitch;
    private String shownQr = "-", shownFiles = "-", shownInbox = "-", shownMode = "-";
    private String pendingMode;
    private long lastSent, lastReceived, lastTick;
    private final List<TileView> mosaic = new ArrayList<>();
    private final AtomicInteger adding = new AtomicInteger();
    private LinearLayout pipeline, steps;
    private TextView pipelineText;
    private ProgressBar pipelineBar;
    private long speedNow;
    private EditText textInput;
    private AlertDialog textDialog;

    @Override protected void onCreate(Bundle state) {
        prefs = new Prefs(this);
        Ui.theme(this, prefs);
        super.onCreate(state);
        ui = new Ui(this, prefs);
        feedback = new Feedback(this);
        look = look();
        TransferService.HUB.deviceName = prefs.name();
        if (state != null) pendingMode = state.getString("pending");
        build();
        publishShortcut();
        if (state != null && state.getString("draft") != null) textDialog(state.getString("draft"));

        if (state == null) {
            handleShare(getIntent());
            handleTile(getIntent());
            if (!prefs.seenHelp()) help();
            else {
                askOnce();
                Updates.daily(this, prefs);
            }
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("pending", pendingMode);
        if (textDialog != null && textDialog.isShowing()) out.putString("draft", textInput.getText().toString());
    }

    private void publishShortcut() {
        try {
            getSystemService(ShortcutManager.class).pushDynamicShortcut(new ShortcutInfo.Builder(this, SHORTCUT)
                    .setShortLabel("Send to iPhone")
                    .setLongLived(true)
                    .setRank(0)
                    .setCategories(Set.of(SHARE_CATEGORY))
                    .setIcon(Icon.createWithResource(this, R.drawable.icon))
                    .setIntent(new Intent(this, MainActivity.class).setAction(Intent.ACTION_MAIN))
                    .build());
        } catch (RuntimeException ignored) {
        }
    }

    private void help() {
        new AlertDialog.Builder(this).setTitle("Send to any iPhone")
                .setMessage("1. Add photos or files\n2. Say if the iPhone is on the same Wi-Fi, or start the hotspot\n"
                        + "3. Point the iPhone Camera at the code\n\nThe iPhone needs no app.")
                .setPositiveButton("Got it", null)
                .setOnDismissListener(d -> {
                    prefs.set("help", true);
                    askOnce();
                }).show();
    }

    private void askOnce() {
        if (prefs.askedPermissions()) return;
        List<String> need = new ArrayList<>();
        need.add(Manifest.permission.POST_NOTIFICATIONS);
        need.add(Manifest.permission.NEARBY_WIFI_DEVICES);
        if (Build.VERSION.SDK_INT >= 37) need.add("android.permission.ACCESS_LOCAL_NETWORK");
        need.removeIf(p -> checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED);
        prefs.set("asked", true);
        if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), 9);
    }

    private void handleTile(Intent intent) {
        if (intent.getComponent() != null && intent.getComponent().getClassName().endsWith(".TileStart")
                && (intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) {
            start(TransferService.WIFI);
        }
    }

    private String look() { return prefs.theme() + "/" + prefs.accentIndex() + "/" + prefs.dark() + "/" + prefs.name(); }

    private void build() {
        LinearLayout screen = ui.column();
        LinearLayout page = ui.column();
        page.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(16));
        ScrollView scroll = new ScrollView(this);
        scroll.setId(android.R.id.list);
        scroll.addView(page);

        LinearLayout top = ui.row();
        LinearLayout title = ui.column();
        title.addView(ui.text("Ferrylane", 28, ui.fg, true));
        title.addView(ui.text(prefs.name() + " → any iPhone", 13, ui.dim, false));
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(ui.iconButton(R.drawable.ic_history, ui.fg, "History",
                v -> startActivity(new Intent(this, HistoryActivity.class))));
        top.addView(ui.iconButton(R.drawable.ic_settings, ui.fg, "Settings",
                v -> startActivity(new Intent(this, SettingsActivity.class))));
        top.setPadding(ui.dp(4), 0, 0, ui.dp(8));
        page.addView(top);

        hero = ui.card(page);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        radar = new RadarView(this, ui.accent);
        radar.setOnClickListener(v -> { feedback.play(Feedback.Cue.TAP); pickFiles(); });
        hero.addView(radar, new LinearLayout.LayoutParams(ui.dp(200), ui.dp(200)));
        headline = ui.text("", 20, ui.fg, true);
        headline.setGravity(Gravity.CENTER);
        headline.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        hero.addView(headline);
        subline = ui.text("", 14, ui.dim, false);
        subline.setGravity(Gravity.CENTER);
        hero.addView(subline);

        stats = ui.row();
        stats.setBaselineAligned(false);
        stats.setGravity(Gravity.TOP);
        statSpeed = stat("Speed");
        statSent = stat("Sent");
        statReceived = stat("Received");
        page.addView(stats);

        pipeline = ui.card(page);
        steps = ui.column();
        pipeline.addView(steps);
        pipelineBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pipelineBar.setMax(1000);
        pipelineBar.setProgressTintList(ColorStateList.valueOf(ui.accent));
        LinearLayout.LayoutParams pb = new LinearLayout.LayoutParams(-1, ui.dp(10));
        pb.topMargin = ui.dp(12);
        pipeline.addView(pipelineBar, pb);
        pipelineText = ui.text("", 13, ui.dim, false);
        pipelineText.setPadding(0, ui.dp(6), 0, 0);
        pipeline.addView(pipelineText);

        session = ui.card(page);
        session.setGravity(Gravity.CENTER_HORIZONTAL);
        tabs = ui.row();
        tabs.setBackground(ui.round(ui.line, 22));
        tabs.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        tabJoin = tab("1 · Connect", false);
        tabOpen = tab("2 · Open files", true);
        session.addView(tabs, new LinearLayout.LayoutParams(-1, -2));
        qrView = new ImageView(this);
        qrView.setBackground(ui.round(Color.WHITE, 20));
        qrView.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
        qrView.setContentDescription("QR code for the iPhone camera");
        LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(ui.dp(256), ui.dp(256));
        qp.topMargin = ui.dp(14);
        session.addView(qrView, qp);
        qrHint = ui.text("", 14, ui.fg, false);
        qrHint.setGravity(Gravity.CENTER);
        qrHint.setPadding(0, ui.dp(10), 0, ui.dp(4));
        session.addView(qrHint);
        qrFix = ui.text("iPhone can't open it? Use the hotspot instead", 14, ui.accent, true);
        qrFix.setGravity(Gravity.CENTER);
        qrFix.setPadding(0, ui.dp(8), 0, ui.dp(8));
        qrFix.setMinHeight(ui.dp(48));
        Ui.asButton(qrFix);
        qrFix.setOnClickListener(v -> start(TransferService.HOTSPOT));
        session.addView(qrFix);
        qrNext = ui.button("iPhone is connected: next code", R.drawable.ic_wifi, true, v -> {
            TransferService.showLink = true; shownQr = "-"; feedback.play(Feedback.Cue.TAP); showQr();
        });
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
        np.topMargin = ui.dp(8);
        session.addView(qrNext, np);
        qrBack = ui.text("iPhone did not connect? Show the first code again", 14, ui.accent, true);
        qrBack.setGravity(Gravity.CENTER);
        qrBack.setPadding(0, ui.dp(8), 0, ui.dp(8));
        qrBack.setMinHeight(ui.dp(48));
        Ui.asButton(qrBack);
        qrBack.setOnClickListener(v -> {
            TransferService.showLink = false; shownQr = "-"; feedback.play(Feedback.Cue.TAP); showQr();
        });
        session.addView(qrBack);
        linkView = ui.text("", 12, ui.dim, false);
        linkView.setGravity(Gravity.CENTER);
        linkView.setTextIsSelectable(true);
        session.addView(linkView);
        linkButtons = ui.row();
        add(linkButtons, ui.button("Copy link", 0, false, v -> copy(TransferService.url, "Link copied")));
        add(linkButtons, ui.button("Share link", 0, false, v -> {
            if (TransferService.url == null) return;
            startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, TransferService.url), "Share link"));
        }));
        linkButtons.setPadding(0, ui.dp(10), 0, 0);
        session.addView(linkButtons, new LinearLayout.LayoutParams(-1, -2));
        keepBox = ui.column();
        keepBox.setPadding(ui.dp(4), ui.dp(12), ui.dp(4), 0);
        keepSwitch = new Switch(this);
        keepSwitch.setText("Same link next time");
        keepSwitch.setTextSize(15);
        keepSwitch.setTextColor(ui.fg);
        int[][] on = {{android.R.attr.state_checked}, {}};
        keepSwitch.setThumbTintList(new ColorStateList(on, new int[]{ui.accent, ui.dim}));
        keepSwitch.setTrackTintList(new ColorStateList(on, new int[]{ui.accent, ui.dim}));
        keepSwitch.setChecked(prefs.keepLink());
        keepSwitch.setOnClickListener(v -> {
            prefs.keepLink(keepSwitch.isChecked(), TransferService.HUB.token);
            feedback.play(Feedback.Cue.TAP);
        });
        keepBox.addView(keepSwitch, new LinearLayout.LayoutParams(-1, -2));
        keepBox.addView(ui.text("Bookmark the page on your laptop and skip the code. "
                + "Use only with devices you trust.", 12, ui.dim, false));
        session.addView(keepBox, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout roomBox = ui.column();
        roomBox.setPadding(ui.dp(4), ui.dp(12), ui.dp(4), 0);
        roomSwitch = new Switch(this);
        roomSwitch.setText("Room: share with everyone");
        roomSwitch.setTextSize(15);
        roomSwitch.setTextColor(ui.fg);
        roomSwitch.setThumbTintList(keepSwitch.getThumbTintList());
        roomSwitch.setTrackTintList(keepSwitch.getTrackTintList());
        roomSwitch.setChecked(TransferService.HUB.room);
        roomSwitch.setOnClickListener(v -> {
            TransferService.HUB.room = roomSwitch.isChecked();
            TransferService.HUB.allowReceive = roomSwitch.isChecked() || prefs.receive();
            feedback.play(Feedback.Cue.TAP);
        });
        roomBox.addView(roomSwitch, new LinearLayout.LayoutParams(-1, -2));
        roomBox.addView(ui.text("For weddings, classes and meetings. Everyone who scans can add photos and files, "
                + "and everyone can see and save them. No internet needed.", 12, ui.dim, false));
        session.addView(roomBox, new LinearLayout.LayoutParams(-1, -2));


        View[] add = {
                ui.tile("Photos", R.drawable.ic_photo, v -> pickPhotos()),
                ui.tile("Files", R.drawable.ic_file, v -> pickFiles()),
                ui.tile("Folder", R.drawable.ic_folder,
                        v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), PICK_FOLDER)),
                ui.tile("Text", R.drawable.ic_text, v -> textDialog(null))};
        LinearLayout tiles = ui.column();
        LinearLayout line = null;
        for (int n = 0; n < add.length; n++) {
            if (n % (ui.bigText() ? 2 : 4) == 0) {
                line = ui.row();
                line.setBaselineAligned(false);
                line.setPadding(0, n == 0 ? 0 : ui.dp(8), 0, 0);
                tiles.addView(line);
            }
            add(line, add[n]);
        }
        tiles.setPadding(0, 0, 0, ui.dp(12));
        page.addView(tiles);

        files = ui.card(page);
        inbox = ui.card(page);

        actions = ui.column();
        actions.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(12));
        if (getResources().getConfiguration().screenHeightDp < 500) actions.setOrientation(LinearLayout.HORIZONTAL);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        screen.addView(actions);
        setContentView(screen);
        ui.window(this, screen);
        shownQr = shownFiles = shownInbox = shownMode = "-";
    }

    private void add(LinearLayout row, View v) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(ui.dp(4), 0, ui.dp(4), 0);
        row.addView(v, p);
    }

    private LinearLayout tab(String label, boolean link) {
        LinearLayout t = ui.row();
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, ui.dp(10), 0, ui.dp(10));
        t.setMinimumHeight(ui.dp(48));
        Ui.asButton(t);
        TextView words = ui.text(label, 14, ui.fg, true);
        words.setGravity(Gravity.CENTER);
        t.addView(words);
        t.setOnClickListener(v -> { TransferService.showLink = link; shownQr = "-"; feedback.play(Feedback.Cue.TAP); showQr(); });
        tabs.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        return t;
    }

    private TextView stat(String label) {
        LinearLayout box = ui.column();
        box.setGravity(Gravity.CENTER);
        box.setBackground(ui.round(ui.card, 18));
        box.setPadding(0, ui.dp(10), 0, ui.dp(10));
        box.setScreenReaderFocusable(true);
        TextView value = ui.text("0", 16, ui.fg, true);
        box.addView(value);
        value.setGravity(Gravity.CENTER);
        TextView name = ui.text(label, 11, ui.dim, false);
        name.setGravity(Gravity.CENTER);
        box.addView(name);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(ui.dp(4), 0, ui.dp(4), ui.dp(12));
        stats.addView(box, p);
        return value;
    }

    private void pickFiles() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
                .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(pick, PICK_FILES);
    }

    private void pickPhotos() {
        try {
            startActivityForResult(new Intent(MediaStore.ACTION_PICK_IMAGES)
                    .putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, MediaStore.getPickImagesMaxLimit()), PICK_PHOTOS);
        } catch (RuntimeException noPicker) {
            pickFiles();
        }
    }

    private void copy(String value, String done) {
        if (value == null) return;
        getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Ferrylane", value));
        feedback.play(Feedback.Cue.ADD);
        toast(done);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleShare(intent);
        handleTile(intent);
    }

    @Override protected void onResume() {
        if (keepSwitch != null) keepSwitch.setChecked(prefs.keepLink());
        if (roomSwitch != null) roomSwitch.setChecked(TransferService.HUB.room);
        super.onResume();
        if (!look.equals(look())) { recreate(); return; }
        main.post(refresh);
    }

    @Override protected void onPause() {
        super.onPause();
        main.removeCallbacks(refresh);
    }

    @Override protected void onDestroy() {
        reader.shutdown();
        super.onDestroy();
    }

    private void handleShare(Intent intent) {
        String action = intent.getAction();
        if (!Intent.ACTION_SEND.equals(action) && !Intent.ACTION_SEND_MULTIPLE.equals(action)) return;
        if ((intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return;
        try {
            getSystemService(ShortcutManager.class).reportShortcutUsed(SHORTCUT);
        } catch (RuntimeException ignored) {
        }
        List<Uri> uris = new ArrayList<>();
        if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            ArrayList<Uri> list = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri.class);
            if (list != null) uris.addAll(list);
        } else {
            Uri one = intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class);
            if (one != null) uris.add(one);
        }
        uris.removeIf(u -> !"content".equals(u.getScheme()) || (u.getAuthority() != null
                && u.getAuthority().startsWith(getPackageName())));
        if (uris.isEmpty()) {
            CharSequence t = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (t != null) TransferService.HUB.outTexts.add(t.toString());
            else toast("Ferrylane can't send that item");
        } else {
            add(uris, "");
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null) return;
        if (request == PICK_FILES || request == PICK_PHOTOS) {
            List<Uri> uris = new ArrayList<>();
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount(); i++) uris.add(clip.getItemAt(i).getUri());
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
            add(uris, "");
        } else if (request == PICK_FOLDER && data.getData() != null) {
            addFolder(data.getData());
        }
    }

    private void add(List<Uri> uris, String folder) {
        adding.addAndGet(uris.size());
        reader.execute(() -> {
            Set<Uri> have = new HashSet<>();
            for (Item i : TransferService.HUB.items) if (i instanceof UriItem) have.add(((UriItem) i).uri);
            for (Uri u : uris) {
                try {
                    if (have.add(u)) TransferService.HUB.items.add(UriItem.of(getContentResolver(), u, folder));
                } catch (RuntimeException e) {
                    main.post(() -> toast("Could not read one file"));
                } finally {
                    adding.decrementAndGet();
                }
            }
            main.post(this::grantToService);
            main.post(() -> feedback.play(Feedback.Cue.ADD));
        });
    }

    private void addFolder(Uri tree) {
        new Thread(() -> {
            try {
                String id = DocumentsContract.getTreeDocumentId(tree);
                String name = "Folder";
                try (Cursor c = getContentResolver().query(DocumentsContract.buildDocumentUriUsingTree(tree, id),
                        new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
                    if (c != null && c.moveToFirst()) name = c.getString(0);
                }
                int[] count = {0};
                walk(tree, id, name.replace('/', '_') + "/", count, 0);
                main.post(this::grantToService);
                main.post(() -> feedback.play(Feedback.Cue.ADD));
                if (count[0] >= MAX_FOLDER_FILES) main.post(() -> toast("Stopped at " + MAX_FOLDER_FILES + " files"));
            } catch (RuntimeException e) {
                main.post(() -> toast("Could not read folder"));
            }
        }).start();
    }

    private void walk(Uri tree, String parent, String path, int[] count, int depth) {
        if (depth > 32) return;
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent);
        try (Cursor c = getContentResolver().query(children, new String[]{
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            while (c != null && c.moveToNext() && count[0] < MAX_FOLDER_FILES) {
                String id = c.getString(0);
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(1))) {
                    walk(tree, id, path + c.getString(2).replace('/', '_') + "/", count, depth + 1);
                } else {
                    Uri doc = DocumentsContract.buildDocumentUriUsingTree(tree, id);
                    TransferService.HUB.items.add(UriItem.of(getContentResolver(), doc, path));
                    count[0]++;
                }
            }
        }
    }

    private void textDialog(String draft) {
        EditText input = new EditText(this);
        input.setHint("Type or paste a link or note");
        if (draft != null) {
            input.setText(draft);
        } else {
            ClipData clip = getSystemService(ClipboardManager.class).getPrimaryClip();
            if (clip != null && clip.getItemCount() > 0 && clip.getItemAt(0).getText() != null) {
                input.setText(clip.getItemAt(0).getText());
            }
        }
        textInput = input;
        textDialog = new AlertDialog.Builder(this).setTitle("Text for the iPhone").setView(ui.padded(input))
                .setPositiveButton("Add", (d, w) -> {
                    String t = input.getText().toString();
                    if (!t.isEmpty()) {
                        TransferService.HUB.outTexts.add(t);
                        feedback.play(Feedback.Cue.ADD);
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    private void start(String mode) {
        List<String> need = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 37) need.add("android.permission.ACCESS_LOCAL_NETWORK");
        if (TransferService.HOTSPOT.equals(mode)) need.add(Manifest.permission.NEARBY_WIFI_DEVICES);
        need.removeIf(p -> checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED);
        if (!need.isEmpty()) {
            pendingMode = mode;
            requestPermissions(need.toArray(new String[0]), 10);
            return;
        }
        feedback.play(Feedback.Cue.TAP);
        Intent i = new Intent(this, TransferService.class).setAction(mode).putExtra("secure", prefs.secure());
        try {
            startForegroundService(i);
        } catch (RuntimeException e) {
            toast("Could not start: " + e.getMessage());
            return;
        }
        grantToService();
        main.postDelayed(this::update, 100);
    }

    private void grantToService() {
        ClipData grants = null;
        for (Item item : TransferService.HUB.snapshot()) {
            if (!(item instanceof UriItem)) continue;
            Uri u = ((UriItem) item).uri;
            if (checkUriPermission(u, android.os.Process.myPid(), android.os.Process.myUid(),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION) != PackageManager.PERMISSION_GRANTED) continue;
            if (grants == null) grants = ClipData.newRawUri("files", u);
            else grants.addItem(new ClipData.Item(u));
            if (grants.getItemCount() >= 200) {
                sendGrants(grants);
                grants = null;
            }
        }
        if (grants != null) sendGrants(grants);
    }

    private void sendGrants(ClipData grants) {
        Intent i = new Intent(this, TransferService.class).setAction(TransferService.GRANT)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(grants);
        try {
            startService(i);
        } catch (RuntimeException ignored) {
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        if (code != 10 || pendingMode == null) return;
        String mode = pendingMode;
        pendingMode = null;
        boolean all = results.length > 0;
        for (int r : results) all &= r == PackageManager.PERMISSION_GRANTED;
        if (all) start(mode);
        else new AlertDialog.Builder(this).setTitle("Permission needed")
                .setMessage("Allow Nearby devices / Local network to share.")
                .setPositiveButton("Open settings", (d, w) -> startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null))))
                .setNegativeButton("Cancel", null).show();
    }

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            measureSpeed();
            update();
            main.postDelayed(this, 700);
        }
    };

    private void measureSpeed() {
        Hub hub = TransferService.HUB;
        long now = SystemClock.elapsedRealtime(), sent = hub.sent.get(), got = hub.received.get();
        long speed = lastTick == 0 ? 0
                : Math.max(0, (sent - lastSent) + (got - lastReceived)) * 1000 / Math.max(1, now - lastTick);
        speedNow = speed;
        lastTick = now;
        lastSent = sent;
        lastReceived = got;
        statSpeed.setText(Formatter.formatShortFileSize(this, speed) + "/s");
        statSent.setText(Formatter.formatShortFileSize(this, sent));
        statReceived.setText(Formatter.formatShortFileSize(this, got));
    }

    void update() {
        Hub hub = TransferService.HUB;
        String mode = TransferService.mode, url = TransferService.url;
        boolean live = url != null, busy = hub.active.get() > 0;
        radar.state(busy ? RadarView.State.BUSY : mode != null ? RadarView.State.LIVE : RadarView.State.IDLE);
        String status = TransferService.status;
        boolean empty = hub.items.isEmpty() && hub.outTexts.isEmpty();
        boolean connected = TransferService.connected;
        boolean scanning = live && !busy && !connected;
        if (busy) {
            say(headline, "Transferring");
            say(subline, "Keep the iPhone page open");
        } else if (live) {
            boolean stuck = !connected && TransferService.WIFI.equals(mode)
                    && System.currentTimeMillis() - TransferService.startedAt > 20_000;
            say(headline, connected ? "iPhone connected"
                    : TransferService.wifiQr != null ? "Connect the iPhone" : "Ready to scan");
            say(subline, status.startsWith("Wi-Fi lost") ? status : stuck ? "Page not opening? This Wi-Fi may block it. Tap Stop sharing, then use the hotspot."
                    : !connected ? status : empty ? "Add files here, or send from the iPhone"
                    : "Download them on the iPhone");
        } else if (mode != null) {
            say(headline, "Starting…");
            say(subline, "");
        } else {
            say(headline, !status.isEmpty() ? "Not sharing" : empty ? "What are you sending?" : "Ready to send");
            say(subline, !status.isEmpty() ? status
                    : empty ? "Tap the circle to add files" : "Tap the circle to add more");
        }

        if (roomSwitch != null && roomSwitch.isChecked() != TransferService.HUB.room) roomSwitch.setChecked(TransferService.HUB.room);
        set(session, live);
        arrange(scanning);
        int tall = getResources().getConfiguration().screenHeightDp;
        int side = ui.dp(scanning && tall < 800 ? 72 : live ? 96
                : !empty ? 112 : Math.max(96, Math.min(200, tall / 4)));
        ViewGroup.LayoutParams size = radar.getLayoutParams();
        if (size.height != side) {
            size.width = size.height = side;
            radar.setLayoutParams(size);
        }
        set(stats, live && !scanning);
        if (mode != null && prefs.keepScreenOn()) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        showActions(mode);
        showQr();
        showFiles();
        showInbox();
        for (TileView t : mosaic) t.tick();
        showPipeline(live, busy);
    }

    private void arrange(boolean codeFirst) {
        LinearLayout page = (LinearLayout) session.getParent();
        boolean first = page.indexOfChild(session) == page.indexOfChild(hero) + 1;
        if (first == codeFirst) return;
        page.removeView(session);
        page.addView(session, page.indexOfChild(codeFirst ? hero : pipeline) + 1);
    }

    private void showPipeline(boolean live, boolean busy) {
        set(pipeline, live);
        if (!live) return;
        long total = 0, done = 0;
        int delivered = 0, count = 0;
        for (Item i : TransferService.HUB.items) {
            count++;
            total += Math.max(0, i.size);
            done += Math.min(Math.max(0, i.size), i.done);
            if (i.fetched || (i.size > 0 && i.done >= i.size)) delivered++;
        }
        boolean complete = count > 0 && delivered == count;
        int stage = complete ? 4 : busy || done > 0 ? 3 : TransferService.connected ? 2 : 1;
        if (steps.getTag() == null || (Integer) steps.getTag() != stage) {
            steps.setTag(stage);
            steps.removeAllViews();
            String[] names = {"Ready", "Connected", "Sending", "Delivered"};
            for (int n = 0; n < names.length; n++) {
                boolean reached = n < stage;
                LinearLayout step = ui.column();
                step.setGravity(Gravity.CENTER);
                TextView dot = ui.text(reached ? "✓" : String.valueOf(n + 1), 13, reached ? Color.WHITE : ui.dim, true);
                dot.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                dot.setGravity(Gravity.CENTER);
                dot.setBackground(ui.round(reached ? (stage == 4 ? ui.good : ui.accent) : ui.line, 15));
                step.addView(dot, new LinearLayout.LayoutParams(ui.dp(30), ui.dp(30)));
                TextView label = ui.text(names[n], 11, reached ? ui.fg : ui.dim, reached);
                label.setGravity(Gravity.CENTER);
                label.setPadding(0, ui.dp(4), 0, 0);
                step.addView(label);
                step.setScreenReaderFocusable(true);
                step.setContentDescription(names[n] + (reached ? ", done" : ", not yet"));
                int across = ui.bigText() ? 2 : 4;
                if (n % across == 0) {
                    LinearLayout row = ui.row();
                    row.setBaselineAligned(false);
                    row.setPadding(0, n == 0 ? 0 : ui.dp(8), 0, 0);
                    steps.addView(row, new LinearLayout.LayoutParams(-1, -2));
                }
                ((LinearLayout) steps.getChildAt(steps.getChildCount() - 1))
                        .addView(step, new LinearLayout.LayoutParams(0, -2, 1));
            }
        }
        boolean moving = done > 0 && total > 0;
        set(pipelineBar, moving);
        if (moving) pipelineBar.setProgress((int) (done * 1000 / total), true);
        String text;
        if (complete) {
            text = "All " + count + (count == 1 ? " file" : " files") + " delivered";
        } else if (moving) {
            text = delivered + " of " + count + " files · " + Formatter.formatShortFileSize(this, done)
                    + " of " + Formatter.formatShortFileSize(this, total);
            if (busy && speedNow > 0) {
                long s = (total - done) / speedNow;
                text += " · " + (s < 60 ? s + " s" : s / 60 + " min " + s % 60 + " s") + " left";
            }
        } else if (busy) {
            text = "Transferring";
        } else if (TransferService.connected) {
            text = count == 0 ? "Connected" : "Waiting for the iPhone to download";
        } else {
            text = "Waiting for the iPhone to scan";
        }
        pipelineText.setText(text);
    }

    private void showActions(String mode) {
        boolean wifi = TransferService.onWifi(this);
        String key = mode + "/" + wifi;
        if (key.equals(shownMode)) return;
        shownMode = key;
        actions.removeAllViews();
        if (mode != null) {
            actions.addView(ui.button("Stop sharing", R.drawable.ic_stop, true, v -> {
                Runnable stop = () -> startService(new Intent(this, TransferService.class).setAction(TransferService.STOP));
                if (TransferService.HUB.active.get() == 0) { stop.run(); return; }
                new AlertDialog.Builder(this).setTitle("Stop while sending?")
                        .setMessage("A transfer is in progress and will be cut off.")
                        .setPositiveButton("Stop", (d, w) -> stop.run())
                        .setNegativeButton("Keep sending", null).show();
            }),
                    new LinearLayout.LayoutParams(-1, -2));
        } else {
            View first, second;
            String ask;
            if (wifi) {
                ask = "How is the iPhone connected?";
                first = ui.card("On this Wi-Fi", "The iPhone uses the same Wi-Fi as this phone. Fastest.",
                        R.drawable.ic_wifi, true, v -> start(TransferService.WIFI));
                second = ui.card("Somewhere else", "Another Wi-Fi or mobile data. This phone makes a hotspot.",
                        R.drawable.ic_hotspot, false, v -> start(TransferService.HOTSPOT));
            } else {
                ask = "This phone is not on Wi-Fi.";
                first = ui.card("Start a hotspot", "No Wi-Fi needed. The iPhone joins this phone.",
                        R.drawable.ic_hotspot, true, v -> start(TransferService.HOTSPOT));
                second = ui.card("My own hotspot is already on", "Use the hotspot you switched on yourself.",
                        R.drawable.ic_wifi, false, v -> start(TransferService.WIFI));
            }
            if (actions.getOrientation() == LinearLayout.VERTICAL) {
                TextView q = ui.text(ask, 14, ui.dim, false);
                q.setGravity(Gravity.CENTER);
                q.setPadding(0, 0, 0, ui.dp(8));
                actions.addView(q, new LinearLayout.LayoutParams(-1, -2));
            }
            actions.addView(first, new LinearLayout.LayoutParams(-1, -2));
            View hot = second;
            boolean across = actions.getOrientation() == LinearLayout.HORIZONTAL;
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(across ? 0 : -1, -2, across ? 1 : 0);
            if (across) {
                p.leftMargin = ui.dp(8);
                actions.getChildAt(0).setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            } else {
                p.topMargin = ui.dp(8);
            }
            actions.addView(hot, p);
        }
    }

    private void showQr() {
        String wifi = TransferService.wifiQr, link = TransferService.url;
        if (link == null) { shownQr = "-"; return; }
        boolean both = wifi != null, open = !both || TransferService.showLink;
        String content = open ? link : wifi;
        String key = content + both + TransferService.band + TransferService.WIFI.equals(TransferService.mode) + TransferService.onWifi(this);
        if (key.equals(shownQr)) return;
        shownQr = key;
        set(tabs, both);
        tabJoin.setSelected(!open);
        tabOpen.setSelected(open);
        tabJoin.setBackground(ui.round(open ? Color.TRANSPARENT : ui.card, 18));
        tabOpen.setBackground(ui.round(open ? ui.card : Color.TRANSPARENT, 18));
        qrView.setImageBitmap(qr(content));
        qrView.setContentDescription(open ? "QR code that opens the files page" : "QR code that joins the hotspot Wi-Fi");
        android.nfc.NfcAdapter nfc = android.nfc.NfcAdapter.getDefaultAdapter(this);
        String tap = nfc == null || both ? "" : nfc.isEnabled() ? ", or tap the iPhone to the back of this phone"
                : ", or turn on NFC in Settings and tap the iPhone to the back of this phone";
        boolean sameWifi = !both && TransferService.WIFI.equals(TransferService.mode) && TransferService.onWifi(this);
        qrHint.setText(open ? "Point the iPhone Camera here" + tap
                + (sameWifi ? "\nThe iPhone must be on the same Wi-Fi as this phone." : "")
                : "Step 1 of 2. On the iPhone, open Camera, scan this code and tap Join.\n"
                + "If it says No Internet, that is fine. Stay connected.");
        if (both && !open && !TransferService.band.isEmpty()) qrHint.setText(qrHint.getText() + "\nFast " + TransferService.band + " hotspot.");
        if (both && open) qrHint.setText("Step 2 of 2. Scan this code with the iPhone Camera.\nThe files page opens in Safari.");
        set(qrFix, sameWifi);
        set(qrNext, both && !open);
        set(qrBack, both && open);
        linkView.setText(open ? link : "");
        set(linkButtons, open);
        set(keepBox, !both);
    }

    private void clearList() {
        TransferService.HUB.items.clear();
        TransferService.HUB.outTexts.clear();
        Thumbs.clear();
    }

    private void askClear() {
        int n = TransferService.HUB.items.size() + TransferService.HUB.outTexts.size();
        if (n < CONFIRM_CLEAR) {
            clearList();
            update();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Clear all " + n + " items?")
                .setMessage("Only this list is cleared. Your files stay on the phone.")
                .setPositiveButton("Clear", (d, w) -> { clearList(); update(); })
                .setNegativeButton("Cancel", null).show();
    }

    private void showFiles() {
        Hub hub = TransferService.HUB;
        List<Item> items = hub.snapshot();
        List<String> texts = new ArrayList<>(hub.outTexts);
        int reading = adding.get();
        StringBuilder key = new StringBuilder().append(reading).append('/').append(items.size()).append('/');
        for (Item i : items) key.append(i.id).append(',');
        for (String t : texts) key.append(t.hashCode()).append(';');
        if (key.toString().equals(shownFiles)) return;
        shownFiles = key.toString();
        mosaic.clear();
        files.removeAllViews();
        set(files, !items.isEmpty() || !texts.isEmpty() || reading > 0);
        if (items.isEmpty() && texts.isEmpty() && reading == 0) return;

        long[] bytes = new long[Kind.values().length];
        int[] counts = new int[bytes.length];
        long total = 0;
        for (Item i : items) {
            int k = Kind.of(i).ordinal();
            bytes[k] += Math.max(0, i.size);
            counts[k]++;
            total += Math.max(0, i.size);
        }

        LinearLayout head = ui.row();
        LinearLayout words = ui.column();
        words.addView(ui.text(items.isEmpty() ? (texts.isEmpty() ? "Reading files" : "Texts to send")
                : Formatter.formatFileSize(this, total), 26, ui.fg, true));
        words.addView(ui.text(reading > 0 ? "Adding " + reading + " more…"
                : items.size() + (items.size() == 1 ? " file ready" : " files ready"), 13, ui.dim, false));
        head.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(ui.link("Clear all", v -> { feedback.play(Feedback.Cue.TAP); askClear(); }));
        files.addView(head);

        if (reading > 0) {
            ProgressBar busy = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            busy.setIndeterminate(true);
            busy.setIndeterminateTintList(ColorStateList.valueOf(ui.accent));
            files.addView(busy, new LinearLayout.LayoutParams(-1, -2));
        }
        if (total > 0) {
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, ui.dp(10));
            mp.setMargins(0, ui.dp(12), 0, ui.dp(8));
            files.addView(new MixBar(this, bytes), mp);
            LinearLayout legend = ui.row();
            for (Kind k : Kind.values()) {
                if (counts[k.ordinal()] == 0) continue;
                TextView dot = ui.text("●  ", 11, k.color, false);
                dot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                legend.addView(dot);
                TextView name = ui.text(k.label + " " + counts[k.ordinal()], 12, ui.dim, false);
                name.setPadding(0, 0, ui.dp(14), 0);
                legend.addView(name);
            }
            HorizontalScrollView scroll = new HorizontalScrollView(this);
            scroll.setHorizontalScrollBarEnabled(false);
            scroll.addView(legend);
            files.addView(scroll);
        }

        if (!items.isEmpty()) {
            int tiles = Math.min(items.size(), MOSAIC);
            LinearLayout line = null;
            for (int n = 0; n < tiles; n++) {
                if (n % 4 == 0) {
                    line = ui.row();
                    line.setBaselineAligned(false);
                    line.setPadding(0, n == 0 ? ui.dp(12) : ui.dp(6), 0, 0);
                    files.addView(line);
                }
                TileView tile = new TileView(this, ui.accent);
                boolean last = n == tiles - 1 && items.size() > tiles;
                tile.bind(items.get(n), false, last ? String.valueOf(items.size() - tiles + 1) : null);
                tile.setOnClickListener(v -> openSelection());
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1);
                tp.setMargins(ui.dp(3), 0, ui.dp(3), 0);
                line.addView(tile, tp);
                mosaic.add(tile);
            }
            for (int n = tiles; n % 4 != 0; n++) line.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
            View review = ui.button("Review and edit selection", R.drawable.ic_photo, false, v -> openSelection());
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
            rp.topMargin = ui.dp(12);
            files.addView(review, rp);
        }
        for (String t : texts) {
            row(files, R.drawable.ic_text, t.replace('\n', ' '), "Text", () -> hub.outTexts.remove(t));
        }
    }

    private void openSelection() {
        feedback.play(Feedback.Cue.TAP);
        startActivity(new Intent(this, SelectionActivity.class));
    }

    private void row(LinearLayout into, int icon, String name, String detail, Runnable remove) {
        LinearLayout r = ui.row();
        r.setPadding(0, ui.dp(6), 0, ui.dp(6));
        ImageView pic = ui.icon(icon, ui.ink);
        pic.setBackground(ui.round(ui.accentSoft, 12));
        pic.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10));
        r.addView(pic, new LinearLayout.LayoutParams(ui.dp(46), ui.dp(46)));
        LinearLayout words = ui.column();
        words.setPadding(ui.dp(12), 0, 0, 0);
        TextView title = ui.text(name, 15, ui.fg, false);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        words.addView(title);
        words.addView(ui.text(detail, 12, ui.dim, false));
        r.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        if (remove != null) {
            r.addView(ui.iconButton(R.drawable.ic_close, ui.dim, "Remove " + name, v -> {
                feedback.play(Feedback.Cue.TAP);
                remove.run();
                update();
            }));
        }
        into.addView(r);
    }

    private void showInbox() {
        List<String> got = new ArrayList<>(TransferService.HUB.inbox), texts = new ArrayList<>(TransferService.HUB.inTexts);
        String key = got.size() + ":" + texts.size() + ":" + (texts.isEmpty() ? "" : texts.get(texts.size() - 1).hashCode());
        if (key.equals(shownInbox)) return;
        shownInbox = key;
        inbox.removeAllViews();
        set(inbox, !got.isEmpty() || !texts.isEmpty());
        if (got.isEmpty() && texts.isEmpty()) return;
        inbox.addView(ui.text("From the iPhone", 15, ui.fg, true));
        for (int n = got.size() - 1; n >= Math.max(0, got.size() - 10); n--) {
            row(inbox, R.drawable.ic_file, got.get(n), "Saved in Downloads/Ferrylane · tap to open", null);
            Uri saved = DownloadsSink.SAVED.get(got.get(n));
            if (saved != null) inbox.getChildAt(inbox.getChildCount() - 1).setOnClickListener(v -> openFile(saved));
        }
        for (String t : texts) {
            row(inbox, R.drawable.ic_text, t.replace('\n', ' '), "Tap to copy", null);
            inbox.getChildAt(inbox.getChildCount() - 1).setOnClickListener(v -> copy(t, "Copied"));
        }
        if (!got.isEmpty()) {
            View open = ui.button("Open Downloads", R.drawable.ic_folder, false, v -> {
                try {
                    startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
                } catch (RuntimeException none) {
                    toast("Open the Files app, then Downloads, then Ferrylane");
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.topMargin = ui.dp(8);
            inbox.addView(open, p);
        }
    }

    private void openFile(Uri uri) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri, getContentResolver().getType(uri))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (RuntimeException e) {
            toast("No app can open this file");
        }
    }

    private Bitmap qr(String content) {
        try {
            BitMatrix m = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0,
                    Map.of(EncodeHintType.CHARACTER_SET, "UTF-8", EncodeHintType.MARGIN, 2));
            int scale = Math.max(1, ui.dp(240) / m.getWidth()), side = m.getWidth() * scale;
            int[] px = new int[side * side];
            for (int y = 0; y < side; y++) {
                for (int x = 0; x < side; x++) px[y * side + x] = m.get(x / scale, y / scale) ? 0xFF111118 : Color.WHITE;
            }
            return Bitmap.createBitmap(px, side, side, Bitmap.Config.ARGB_8888);
        } catch (WriterException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void say(TextView t, String s) {
        if (!s.contentEquals(t.getText())) t.setText(s);
    }

    private static void set(View v, boolean show) {
        int want = show ? View.VISIBLE : View.GONE;
        if (v.getVisibility() != want) v.setVisibility(want);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
