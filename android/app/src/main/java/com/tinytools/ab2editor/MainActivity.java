package com.tinytools.ab2editor;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int RC_PERM = 1, RC_TREE = 2;
    private final ExecutorService bg = Executors.newSingleThreadExecutor();

    private Ui u;
    private SharedPreferences prefs;
    private File stage, backups;
    private Access access;
    private String plain;           // decrypted save text, once loaded
    private byte[] indexBytes;

    private TextView stAccess, stKey, stLoad, stInstall;
    private LinearLayout summaryBox;
    private EditText keyBox;
    private Switch swHats, swSling;
    private final Map<String, EditText> fields = new LinkedHashMap<>();
    private final Map<String, Switch> birdSw = new LinkedHashMap<>();
    private final Map<String, String> fieldLabel = new LinkedHashMap<>();

    // ------------------------------------------------------------------ screen
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        u = new Ui(this);
        prefs = getSharedPreferences("ab2", MODE_PRIVATE);
        File base = getExternalFilesDir(null);
        if (base == null) base = getFilesDir();
        stage = new File(base, "stage");
        backups = new File(base, "backups");
        stage.mkdirs();
        backups.mkdirs();
        Access.Rename.marker = new File(getFilesDir(), "rename.marker");

        Window w = getWindow();
        if (Build.VERSION.SDK_INT >= 21) w.setStatusBarColor(u.bg);
        if (Build.VERSION.SDK_INT >= 23 && !u.dark) w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(u.bg);
        sv.setFillViewport(true);
        LinearLayout root = u.vertical();
        root.setPadding(u.dp(14), u.dp(12), u.dp(14), u.dp(32));
        sv.addView(root);
        setContentView(sv);

        header(root);
        cardConnect(root);
        cardKey(root);
        cardLoad(root);
        cardCurrencies(root);
        cardSpells(root);
        cardProgress(root);
        cardUnlock(root);
        cardInstall(root);

        TextView foot = u.text("Use at your own risk. Editing game data can affect your account, so keep your backups. Not affiliated with Rovio.", 12, u.slate, false);
        foot.setPadding(u.dp(4), u.dp(18), u.dp(4), 0);
        root.addView(foot);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Build.VERSION.SDK_INT >= 30 && stAccess != null) {
            bg.execute(() -> {
                try {
                    if (Access.Rename.allowed() && Access.Rename.repair())
                        say(stAccess, Ui.WARN, "The 'data' folder had been left renamed by an earlier run. It was renamed back just now. Nothing was lost.");
                } catch (Throwable e) {
                    say(stAccess, Ui.ERR, "✖ " + e.getMessage());
                }
            });
        }
    }

    private void header(LinearLayout root) {
        LinearLayout h = u.vertical();
        h.setPadding(u.dp(20), u.dp(20), u.dp(20), u.dp(20));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#FF9A3D"), Color.parseColor("#E5530A")});
        g.setCornerRadius(u.dp(24));
        h.setBackground(g);
        TextView t = u.text("🐦 AB2 Save Editor", 26, Color.WHITE, true);
        h.addView(t);
        TextView s = u.text("Android · v1.2 · made with ♥ by Shahzaib", 13, Color.parseColor("#FFF1E3"), false);
        s.setPadding(0, u.dp(4), 0, u.dp(12));
        h.addView(s);
        LinearLayout row = u.horizontal();
        Button how = u.chip("📖 How to (10 languages)", v -> showGuide());
        how.setBackground(u.round(Color.parseColor("#FFFFFF"), 16));
        how.setTextColor(Color.parseColor("#8A3F00"));
        row.addView(how);
        h.addView(row);
        root.addView(h);
    }

    private void cardConnect(LinearLayout root) {
        LinearLayout c = u.card(root, "1", "Connect to the game", "Close Angry Birds 2 first. Press the method that works on your phone, then Check access.");
        LinearLayout r1 = u.horizontal();
        r1.addView(u.secondary("🧪 Rename trick", v -> useRenameTrick()), half(0));
        r1.addView(u.secondary("📂 Pick folder", v -> pickFolder()), half(8));
        c.addView(r1, u.lp(-1, -2, 10));
        LinearLayout r2 = u.horizontal();
        r2.addView(u.secondary("🔓 Shizuku", v -> {
            if (!ShizukuHelper.running()) say(stAccess, Ui.WARN, "Shizuku is not running. Install it, start it with Wireless Debugging, then try again.");
            else { ShizukuHelper.request(); say(stAccess, Ui.INFO, "Allow the prompt, then press Check access."); }
        }), half(0));
        r2.addView(u.secondary("🛠 Fix data folder", v -> fixDataName()), half(8));
        c.addView(r2, u.lp(-1, -2, 8));
        c.addView(u.primary("🔍 Check access", v -> checkAccess()), u.lp(-1, -2, 12));
        stAccess = u.statusView();
        c.addView(stAccess, u.lp(-1, -2, 10));
    }

    private LinearLayout.LayoutParams half(int leftMarginDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        p.leftMargin = u.dp(leftMarginDp);
        return p;
    }

    private void cardKey(LinearLayout root) {
        boolean has = prefs.getString("key", null) != null;
        LinearLayout c = u.card(root, "2", "Your key", "512 characters (0–9, a–f). It stays only on this phone.");
        keyBox = new EditText(this);
        keyBox.setHint("Paste the key here");
        keyBox.setTextSize(11);
        keyBox.setTextColor(u.ink);
        keyBox.setHintTextColor(u.slate);
        keyBox.setBackground(u.outline(u.field, u.line, 12));
        keyBox.setPadding(u.dp(12), u.dp(10), u.dp(12), u.dp(10));
        keyBox.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        c.addView(keyBox, u.lp(-1, -2, 10));
        c.addView(u.secondary("💾 Save key", v -> saveKey()), u.lp(-1, -2, 8));
        stKey = u.statusView();
        c.addView(stKey, u.lp(-1, -2, 10));
        if (has) u.status(stKey, Ui.OK, "✔ A key is saved on this phone.");
    }

    private void cardLoad(LinearLayout root) {
        LinearLayout c = u.card(root, "3", "Your save now", "It loads by itself after Check access. Press the button to reload.");
        summaryBox = u.vertical();
        c.addView(summaryBox, u.lp(-1, -2, 8));
        c.addView(u.secondary("📥 Load my save", v -> loadSave()), u.lp(-1, -2, 8));
        stLoad = u.statusView();
        c.addView(stLoad, u.lp(-1, -2, 10));
    }

    private void addField(LinearLayout row, String id, String label, int leftMargin) {
        LinearLayout col = u.vertical();
        col.addView(u.text(label, 12, u.slate, false));
        EditText e = u.number("keep");
        col.addView(e, u.lp(-1, -2, 4));
        fields.put(id, e);
        fieldLabel.put(id, label);
        row.addView(col, half(leftMargin));
    }

    private void pair(LinearLayout parent, String id1, String l1, String id2, String l2) {
        LinearLayout row = u.horizontal();
        row.setGravity(Gravity.TOP);
        addField(row, id1, l1, 0);
        if (id2 != null) addField(row, id2, l2, 10);
        else row.addView(new View(this), half(10));
        parent.addView(row, u.lp(-1, -2, 10));
    }

    private void cardCurrencies(LinearLayout root) {
        LinearLayout c = u.card(root, "4", "Currencies", "Leave a box empty to keep it. Limit: 999,999,999.");
        pair(c, "gems", "Gems", "pearls", "Black Pearls");
        pair(c, "tokens", "Bird tokens", "arena", "Arena tickets");
        pair(c, "express", "Express tickets", "entry", "Entry tickets");
        pair(c, "arenaC", "Arena match tickets", "spins", "Pearl free spins");
        pair(c, "energy", "Energy (lives)", "dEnergy", "Daily challenge energy");
        LinearLayout chips = u.horizontal();
        chips.addView(u.chip("Max all currencies", v -> {
            for (String id : new String[]{"gems", "pearls", "tokens", "arena", "express", "entry"}) fields.get(id).setText("999999999");
            fields.get("arenaC").setText("9999");
        }));
        c.addView(chips, u.lp(-2, -2, 12));
    }

    private void cardSpells(LinearLayout root) {
        LinearLayout c = u.card(root, "5", "Spells", "How many of each spell you want (0–" + SaveEditor.MAX_SPELLS + ").");
        String[][] sp = SaveEditor.SPELLS;
        for (int i = 0; i < sp.length; i += 2) {
            boolean two = i + 1 < sp.length;
            pair(c, "sp_" + sp[i][0], sp[i][1], two ? "sp_" + sp[i + 1][0] : null, two ? sp[i + 1][1] : null);
        }
        LinearLayout chips = u.horizontal();
        chips.addView(u.chip("All spells 999", v -> { for (String[] s : SaveEditor.SPELLS) fields.get("sp_" + s[0]).setText("999"); }));
        c.addView(chips, u.lp(-2, -2, 12));
    }

    private void cardProgress(LinearLayout root) {
        LinearLayout c = u.card(root, "6", "Journey and bird power", "Journey = how far the map is unlocked.");
        pair(c, "journey", "Unlock journey up to (1–" + SaveEditor.MAX_JOURNEY + ")", "moveTo", "Move me to level (optional)");
        pair(c, "birdLevel", "Bird level for ALL birds (1–" + SaveEditor.MAX_BIRD_LEVEL + ")", null, null);
        LinearLayout chips = u.horizontal();
        chips.addView(u.chip("Legendary (50)", v -> fields.get("birdLevel").setText("50")));
        Button mx = u.chip("Max (700)", v -> fields.get("birdLevel").setText("700"));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.leftMargin = u.dp(8);
        chips.addView(mx, p);
        c.addView(chips, u.lp(-2, -2, 10));
        TextView n = u.text("50 and up is Legendary. Above " + SaveEditor.KNOWN_TABLE_TOP + " the token amount is a guess that loaded fine on a real phone. If the game shows a lower level, tell the developer.", 12, u.slate, false);
        n.setPadding(0, u.dp(8), 0, 0);
        c.addView(n);
    }

    private void cardUnlock(LinearLayout root) {
        LinearLayout c = u.card(root, "7", "Unlock", "Switch on what you want. Birds you already have are shown as unlocked.");
        TextView l1 = u.text("BIRDS", 12, u.accentInk, true);
        l1.setPadding(0, u.dp(12), 0, u.dp(2));
        c.addView(l1);
        for (Birds.Bird b : Birds.ALL) {
            Switch sw = u.toggle(c, b.name, b.core ? "Flock bird" : "Guest bird", b.color);
            birdSw.put(b.id, sw);
        }
        LinearLayout chips = u.horizontal();
        chips.addView(u.chip("Select all missing", v -> { for (Switch s : birdSw.values()) if (s.isEnabled()) s.setChecked(true); }));
        c.addView(chips, u.lp(-2, -2, 8));
        TextView l2 = u.text("HATS", 12, u.accentInk, true);
        l2.setPadding(0, u.dp(14), 0, u.dp(2));
        c.addView(l2);
        swHats = u.toggle(c, "All hats", "Every set, every bird, every upgrade level", 0);
        swSling = u.toggle(c, "Max slingshot", "Marks every upgradeable hat set as fully upgraded", 0);
    }

    private void cardInstall(LinearLayout root) {
        LinearLayout c = u.card(root, "8", "Put it in the game", "A backup of the game's save is made automatically every time you press Check access.");
        c.addView(u.primary("🚀 Apply & install", v -> confirmInstall()), u.lp(-1, -2, 12));
        c.addView(u.secondary("♻️ Restore a backup", v -> pickBackup()), u.lp(-1, -2, 8));
        stInstall = u.statusView();
        c.addView(stInstall, u.lp(-1, -2, 10));
    }

    // ------------------------------------------------------------------ small helpers
    private void onUi(Runnable r) { runOnUiThread(r); }

    private void say(TextView t, int kind, String msg) { onUi(() -> u.status(t, kind, msg)); }

    private Long lng(String id) {
        String s = fields.get(id).getText().toString().trim();
        if (s.isEmpty()) return null;
        try { return Long.parseLong(s); }
        catch (NumberFormatException x) { throw new IllegalArgumentException("Not a number in '" + fieldLabel.get(id) + "': " + s); }
    }

    private Integer integer(String id) {
        Long l = lng(id);
        if (l == null) return null;
        if (l > Integer.MAX_VALUE) throw new IllegalArgumentException("Number too big in '" + fieldLabel.get(id) + "'");
        return l.intValue();
    }

    // ------------------------------------------------------------------ access
    private Access.Runner rootRunner() {
        return (cmd, out) -> {
            Process p = new ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start();
            try (InputStream in = p.getInputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) out.append(new String(buf, 0, n, "UTF-8"));
            }
            return p.waitFor();
        };
    }

    private Access detect() {
        try {   // 1) root
            StringBuilder o = new StringBuilder();
            if (rootRunner().run("id", o) == 0 && o.toString().contains("uid=0")) return new Access.Shell("Root", rootRunner());
        } catch (Throwable ignored) { }
        if (ShizukuHelper.running() && ShizukuHelper.granted()) return new Access.Shell("Shizuku", ShizukuHelper.runner());
        if (prefs.getBoolean("rename", false) && Build.VERSION.SDK_INT >= 30 && Access.Rename.allowed()) return new Access.Rename();
        if (Build.VERSION.SDK_INT <= 29) return new Access.Direct();
        if (Build.VERSION.SDK_INT <= 32) {
            String t = prefs.getString("tree", null);
            if (t != null) return new Access.Saf(this, Uri.parse(t));
        }
        return null;
    }

    private String noAccessText() {
        if (Build.VERSION.SDK_INT <= 32)
            return "Press “Pick folder” and choose Android › data › " + Access.PKG + ", or use the Rename trick, root or Shizuku. Then press Check access again.";
        return "Android 13 and newer blocks apps from the game's folder. Press “Rename trick” (no root), or use root, or Shizuku. Then press Check access.";
    }

    private void checkAccess() {
        if (Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT <= 29
                && checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE}, RC_PERM);
            u.status(stAccess, Ui.INFO, "Please allow storage access in the prompt.");
            return;
        }
        u.status(stAccess, Ui.INFO, "Checking… (a root prompt may appear)");
        bg.execute(() -> {
            Access a = detect();
            if (a == null) { say(stAccess, Ui.WARN, noAccessText()); return; }
            try {
                a.pull(stage);
                File s = Access.findSave(stage);
                if (s == null) throw new Exception("The game's save file was not found. Open the game once, then close it.");
                File bk = new File(backups, "game_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()));
                bk.mkdirs();
                for (File f : stage.listFiles()) Access.copyFile(f, new File(bk, f.getName()));
                access = a;
                plain = null;
                String ms = a.lastMs >= 0 ? " The folder had its other name for " + a.lastMs + " ms." : "";
                say(stAccess, Ui.OK, "✔ " + a.name() + ": save found (" + s.length() + " bytes). Backup saved." + ms);
                if (Ab2Core.cleanHex(prefs.getString("key", "")) != null) loadSave();
            } catch (Exception e) {
                say(stAccess, Ui.ERR, "✖ " + a.name() + ": " + e.getMessage());
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int rc, String[] perms, int[] res) {
        super.onRequestPermissionsResult(rc, perms, res);
        if (rc == RC_PERM) checkAccess();
    }

    private void pickFolder() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        if (Build.VERSION.SDK_INT >= 26)
            i.putExtra("android.provider.extra.INITIAL_URI",
                    Uri.parse("content://com.android.externalstorage.documents/document/primary%3AAndroid%2Fdata%2F" + Access.PKG));
        try { startActivityForResult(i, RC_TREE); }
        catch (Exception e) { u.status(stAccess, Ui.ERR, "This phone has no folder picker."); }
    }

    @Override
    protected void onActivityResult(int rc, int res, Intent data) {
        super.onActivityResult(rc, res, data);
        if (rc == RC_TREE && res == RESULT_OK && data != null && data.getData() != null) {
            Uri t = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(t, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Exception ignored) { }
            prefs.edit().putString("tree", t.toString()).apply();
            checkAccess();
        }
    }

    // ------------------------------------------------------------------ rename trick
    private void useRenameTrick() {
        if (Build.VERSION.SDK_INT < 30) { u.status(stAccess, Ui.WARN, "The rename trick is for Android 11 and newer. On older phones use Check access."); return; }
        if (!Access.Rename.allowed()) {
            u.status(stAccess, Ui.INFO, "Allow “All files access” for this app in the screen that opens, come back, then press the button again.");
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                try { startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); }
                catch (Exception e2) { u.status(stAccess, Ui.WARN, "Open Settings > Apps > this app > Permissions > All files access, and allow it."); }
            }
            return;
        }
        new AlertDialog.Builder(this).setTitle("Use the rename trick?")
                .setMessage("The app renames Android/data for a few milliseconds, copies the save, and renames it back. Close Angry Birds 2 first. If the app is ever stopped in the middle, it renames the folder back by itself the next time it opens.")
                .setPositiveButton("Do it", (d, w) -> { prefs.edit().putBoolean("rename", true).apply(); checkAccess(); })
                .setNegativeButton("Cancel", null).show();
    }

    private void fixDataName() {
        if (Build.VERSION.SDK_INT < 30 || !Access.Rename.allowed()) { u.status(stAccess, Ui.INFO, "Nothing to fix. (This needs “All files access”.)"); return; }
        bg.execute(() -> {
            try {
                if (Access.Rename.repair()) say(stAccess, Ui.OK, "✔ The 'data' folder was renamed back.");
                else say(stAccess, Ui.OK, "✔ The 'data' folder has its normal name.");
            } catch (Exception e) {
                say(stAccess, Ui.ERR, "✖ " + e.getMessage());
            }
        });
    }

    private String costumeList() throws Exception {
        try (InputStream in = getAssets().open("costume-config.json")) {
            java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            return b.toString("UTF-8");
        }
    }

    // ------------------------------------------------------------------ key / load
    private void saveKey() {
        byte[] k = Ab2Core.cleanHex(keyBox.getText().toString());
        if (k == null) { u.status(stKey, Ui.ERR, "✖ That is not a valid key: it must be exactly 512 characters (0–9, a–f)."); return; }
        prefs.edit().putString("key", keyBox.getText().toString().replaceAll("\\s+", "")).apply();
        keyBox.setText("");
        u.status(stKey, Ui.OK, "✔ Key saved on this phone.");
    }

    private void loadSave() {
        bg.execute(() -> {
            try {
                if (access == null) throw new Exception("Do step 1 first (Check access).");
                byte[] key = Ab2Core.cleanHex(prefs.getString("key", ""));
                if (key == null) throw new Exception("Do step 2 first (save your key).");
                indexBytes = Access.readAll(new File(stage, Ab2Core.INDEX_NAME));
                plain = Ab2Core.decrypt(Access.readAll(Access.findSave(stage)), indexBytes, key);
                final SaveEditor.Info in = SaveEditor.info(plain);
                if (in.error != null) throw new Exception(in.error);
                onUi(() -> showInfo(in));
                say(stLoad, Ui.OK, "✔ Loaded. The boxes below show what you have now.");
            } catch (Exception e) {
                plain = null;
                say(stLoad, Ui.ERR, "✖ " + e.getMessage());
            }
        });
    }

    private void tile(LinearLayout row, String label, String value, int leftMargin) {
        LinearLayout t = u.vertical();
        t.setPadding(u.dp(12), u.dp(10), u.dp(12), u.dp(10));
        t.setBackground(u.round(u.field, 12));
        t.addView(u.text(label, 11, u.slate, false));
        t.addView(u.text(value, 17, u.ink, true));
        row.addView(t, half(leftMargin));
    }

    private static String n(long v) { return String.format(Locale.US, "%,d", v); }

    private void showInfo(SaveEditor.Info in) {
        summaryBox.removeAllViews();
        String[][] rows = {
                {"Gems", n(in.gems), "Black Pearls", n(in.pearls)},
                {"Highest bird level", String.valueOf(in.highestBirdLevel), "Birds unlocked", in.birds.size() + " of " + Birds.ALL.length},
                {"Journey unlocked", String.valueOf(in.journeyUnlocked), "Hat parts", n(in.hatParts)}};
        for (String[] r : rows) {
            LinearLayout row = u.horizontal();
            tile(row, r[0], r[1], 0);
            tile(row, r[2], r[3], 8);
            summaryBox.addView(row, u.lp(-1, -2, 8));
        }
        Map<String, Long> now = new LinkedHashMap<>();
        now.put("gems", in.gems); now.put("pearls", in.pearls); now.put("tokens", in.freeTokens); now.put("arena", in.arena);
        now.put("express", in.express); now.put("entry", in.entry); now.put("arenaC", in.arenaConsumable);
        now.put("spins", (long) in.whirlSpins); now.put("energy", (long) in.energy); now.put("dEnergy", (long) in.dailyEnergy);
        now.put("journey", (long) in.journeyUnlocked); now.put("moveTo", (long) in.position); now.put("birdLevel", (long) in.highestBirdLevel);
        for (Map.Entry<String, Long> e : now.entrySet()) {
            EditText f = fields.get(e.getKey());
            if (f != null) f.setHint("now " + n(e.getValue()));
        }
        for (String[] s : SaveEditor.SPELLS) {
            Integer v = in.spells.get(s[0]);
            fields.get("sp_" + s[0]).setHint("now " + (v == null ? 0 : v));
        }
        for (Birds.Bird b : Birds.ALL) {
            Switch sw = birdSw.get(b.id);
            boolean owned = in.birds.contains(b.id);
            sw.setChecked(owned);
            sw.setEnabled(!owned);
        }
        swHats.setChecked(false);
        swSling.setChecked(false);
    }

    // ------------------------------------------------------------------ apply + install
    private void confirmInstall() {
        new AlertDialog.Builder(this).setTitle("Apply and install?")
                .setMessage("Is Angry Birds 2 closed? This writes your changes into the game's save. The original was already backed up when you pressed Check access.")
                .setPositiveButton("Install", (d, w) -> applyAndInstall())
                .setNegativeButton("Cancel", null).show();
    }

    private void applyAndInstall() {
        final SaveEditor.Request r = new SaveEditor.Request();
        try {
            r.gems = lng("gems"); r.pearls = lng("pearls"); r.freeTokens = lng("tokens"); r.arena = lng("arena");
            r.express = lng("express"); r.entry = lng("entry"); r.arenaConsumable = lng("arenaC");
            r.energy = integer("energy"); r.dailyEnergy = integer("dEnergy"); r.whirlSpins = integer("spins");
            r.journeyUnlock = integer("journey"); r.moveToLevel = integer("moveTo"); r.birdLevel = integer("birdLevel");
            for (String[] s : SaveEditor.SPELLS) {
                Integer v = integer("sp_" + s[0]);
                if (v != null) r.spells.put(s[0], v);
            }
            for (Map.Entry<String, Switch> e : birdSw.entrySet())
                if (e.getValue().isEnabled() && e.getValue().isChecked()) r.unlockBirds.add(e.getKey());
            r.allHats = swHats.isChecked();
            r.slingshotMax = swSling.isChecked();
            if (r.allHats || r.slingshotMax) r.costumeConfig = costumeList();
        } catch (IllegalArgumentException e) { u.status(stInstall, Ui.ERR, "✖ " + e.getMessage()); return; }
        catch (Exception e) { u.status(stInstall, Ui.ERR, "✖ Could not read the hat list: " + e.getMessage()); return; }
        u.status(stInstall, Ui.INFO, "Working…");
        bg.execute(() -> {
            try {
                if (access == null) throw new Exception("Do step 1 first (Check access).");
                if (plain == null) throw new Exception("Your save is not loaded yet. Do steps 2 and 3 first.");
                byte[] key = Ab2Core.cleanHex(prefs.getString("key", ""));
                String edited = SaveEditor.apply(plain, r);
                byte[] enc = Ab2Core.encrypt(edited, indexBytes, key);
                if (!Ab2Core.decrypt(enc, indexBytes, key).equals(edited)) throw new Exception("Safety check failed. Nothing was changed.");
                Access.writeAll(Access.findSave(stage), enc);
                access.push(stage);
                plain = edited;
                final SaveEditor.Info in = SaveEditor.info(plain);
                onUi(() -> showInfo(in));
                String ms = access.lastMs >= 0 ? " The folder had its other name for " + access.lastMs + " ms." : "";
                say(stInstall, Ui.OK, "✔ Installed and checked. Open the game (it needs internet to load)." + ms);
            } catch (IllegalArgumentException e) {
                say(stInstall, Ui.ERR, "✖ " + e.getMessage());
            } catch (Exception e) {
                say(stInstall, Ui.ERR, "✖ " + e.getMessage());
            }
        });
    }

    private void pickBackup() {
        File[] dirs = backups.listFiles();
        if (dirs == null || dirs.length == 0) { u.status(stInstall, Ui.INFO, "No backups yet."); return; }
        Arrays.sort(dirs, Collections.reverseOrder());
        final File[] list = dirs;
        String[] names = new String[list.length];
        for (int i = 0; i < list.length; i++) names[i] = list[i].getName();
        new AlertDialog.Builder(this).setTitle("Restore which backup?")
                .setItems(names, (d, i) -> askCode(list[i])).show();
    }

    private void askCode(File backup) {
        final EditText code = new EditText(this);
        code.setHint("222");
        code.setInputType(InputType.TYPE_CLASS_NUMBER);
        new AlertDialog.Builder(this).setTitle("Type 222 to restore")
                .setMessage("This puts the backup " + backup.getName() + " back into the game.")
                .setView(code)
                .setPositiveButton("Restore", (d, w) -> {
                    if (!"222".equals(code.getText().toString().trim())) { u.status(stInstall, Ui.WARN, "Wrong code. Nothing was restored."); return; }
                    restore(backup);
                }).setNegativeButton("Cancel", null).show();
    }

    private void restore(File backup) {
        bg.execute(() -> {
            try {
                if (access == null) throw new Exception("Do step 1 first.");
                File[] files = backup.listFiles();
                if (files == null) throw new Exception("That backup is empty.");
                Access.clean(stage);
                for (File f : files) Access.copyFile(f, new File(stage, f.getName()));
                access.push(stage);       // refuses if the game's index no longer matches the backup's (see Access.indexChanged)
                plain = null;
                say(stInstall, Ui.OK, "✔ Restored " + backup.getName() + ". Press Check access to load it again before editing.");
            } catch (Exception e) {
                say(stInstall, Ui.ERR, "✖ " + e.getMessage());
            }
        });
    }

    // ------------------------------------------------------------------ how-to
    private void showGuide() {
        LinearLayout box = u.vertical();
        box.setPadding(u.dp(14), u.dp(8), u.dp(14), u.dp(8));
        Spinner sp = new Spinner(this);
        String[] labels = new String[Guide.LANGS.length];
        for (int i = 0; i < labels.length; i++) labels[i] = Guide.LANGS[i][1];
        sp.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
        box.addView(sp);
        final TextView tv = u.text("", 15, Color.parseColor("#22364D"), false);
        tv.setPadding(0, u.dp(10), 0, 0);
        ScrollView s = new ScrollView(this);
        s.addView(tv);
        box.addView(s, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, u.dp(380)));
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                String code = Guide.LANGS[pos][0];
                tv.setText(Guide.load(MainActivity.this, code));
                boolean rtl = Guide.rtl(code);
                tv.setTextDirection(rtl ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
                tv.setGravity(rtl ? Gravity.END : Gravity.START);
            }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
        new AlertDialog.Builder(this).setTitle("📖 How to").setView(box).setPositiveButton("Close", null).show();
    }
}
