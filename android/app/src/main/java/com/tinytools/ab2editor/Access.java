package com.tinytools.ab2editor;

import android.content.Context;
import android.net.Uri;

import androidx.documentfile.provider.DocumentFile;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Ways to reach the game's save folder. Every method copies the save and 'index' into a
 * staging folder (pull), and copies the edited save back (push). The editing itself always
 * happens on the staging copy.
 */
public abstract class Access {
    public static final String PKG = "com.rovio.baba";
    public static final String SRC = "/storage/emulated/0/Android/data/" + PKG + "/files/save";
    private static final String SAVE_PREFIX = Ab2Core.SAVE_NAME.substring(0, 40).toUpperCase();

    public abstract String name();
    public abstract void pull(File stage) throws Exception;
    public abstract void push(File stage) throws Exception;

    static boolean isSave(String n) { return n != null && n.toUpperCase().startsWith(SAVE_PREFIX); }
    static boolean isWanted(String n) { return isSave(n) || Ab2Core.INDEX_NAME.equals(n); }

    public static File findSave(File dir) {
        File[] fs = dir.listFiles();
        if (fs != null) for (File f : fs) if (isSave(f.getName())) return f;
        return null;
    }

    /** Thrown when the game made a new 'index' after we copied the save: our edited save would no longer fit it. */
    static IOException indexChanged() {
        return new IOException("The game's 'index' changed since the save was read (the game was opened). Nothing was written. Close the game, press Check access and load again.");
    }

    static boolean same(byte[] a, byte[] b) { return java.util.Arrays.equals(a, b); }

    /** Milliseconds the last pull or push needed (for the rename trick: how long the folder had its other name). */
    public long lastMs = -1;

    static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        out.flush();
    }

    static void copyFile(File a, File b) throws IOException {
        try (InputStream in = new FileInputStream(a); OutputStream out = new FileOutputStream(b, false)) { copy(in, out); }
    }

    static byte[] readAll(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
            copy(in, b);
            return b.toByteArray();
        }
    }

    static void writeAll(File f, byte[] data) throws IOException {
        try (OutputStream out = new FileOutputStream(f, false)) { out.write(data); out.flush(); }
    }

    static void clean(File stage) {
        stage.mkdirs();
        File[] fs = stage.listFiles();
        if (fs != null) for (File f : fs) f.delete();
    }

    // ----- Android 10 and older: plain storage permission -------------------------------
    public static class Direct extends Access {
        public String name() { return "Storage permission (Android 10 and older)"; }

        public void pull(File stage) throws Exception {
            File dir = new File(SRC);
            File[] fs = dir.listFiles();
            if (fs == null) throw new IOException("Cannot read " + SRC + ". Is the storage permission allowed, and has the game been opened once?");
            clean(stage);
            for (File f : fs) if (f.isFile() && isWanted(f.getName())) copyFile(f, new File(stage, f.getName()));
        }

        public void push(File stage) throws Exception {
            File s = findSave(stage);
            if (s == null) throw new IOException("Nothing to install: the staging save is missing.");
            File idx = new File(SRC, Ab2Core.INDEX_NAME);
            if (idx.exists() && !same(readAll(idx), readAll(new File(stage, Ab2Core.INDEX_NAME)))) throw indexChanged();
            File target = new File(SRC, s.getName());
            copyFile(s, target);
            if (!same(readAll(target), readAll(s))) throw new IOException("The save was written but did not read back the same. Restore a backup and try again.");
        }
    }

    // ----- Android 11 and 12: the folder picker (SAF) -----------------------------------
    public static class Saf extends Access {
        private final Context ctx;
        private final Uri tree;

        public Saf(Context ctx, Uri tree) { this.ctx = ctx; this.tree = tree; }

        public String name() { return "Folder picker (Android 11 and 12)"; }

        private static DocumentFile find(DocumentFile d, int depth) {
            if (d == null || depth > 5) return null;
            if ("save".equals(d.getName()) && d.isDirectory()) return d;
            for (DocumentFile c : d.listFiles()) {
                String n = c.getName();
                if (c.isDirectory() && ("save".equals(n) || "files".equals(n) || PKG.equals(n) || "data".equals(n) || "Android".equals(n))) {
                    DocumentFile r = find(c, depth + 1);
                    if (r != null) return r;
                }
            }
            return null;
        }

        private DocumentFile saveDir() throws IOException {
            DocumentFile r = find(DocumentFile.fromTreeUri(ctx, tree), 0);
            if (r == null) throw new IOException("The picked folder does not contain the game's 'save' folder. Pick Android > data > " + PKG + " (or its 'files' / 'save' folder).");
            return r;
        }

        public void pull(File stage) throws Exception {
            DocumentFile dir = saveDir();
            clean(stage);
            for (DocumentFile f : dir.listFiles()) {
                if (f.isFile() && isWanted(f.getName())) {
                    try (InputStream in = ctx.getContentResolver().openInputStream(f.getUri());
                         OutputStream out = new FileOutputStream(new File(stage, f.getName()))) { copy(in, out); }
                }
            }
        }

        public void push(File stage) throws Exception {
            File s = findSave(stage);
            if (s == null) throw new IOException("Nothing to install: the staging save is missing.");
            DocumentFile target = null, gameIdx = null;
            for (DocumentFile f : saveDir().listFiles()) {
                if (s.getName().equals(f.getName())) target = f;
                if (Ab2Core.INDEX_NAME.equals(f.getName())) gameIdx = f;
            }
            if (gameIdx != null) {
                java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
                try (InputStream in = ctx.getContentResolver().openInputStream(gameIdx.getUri())) { copy(in, b); }
                if (!same(b.toByteArray(), readAll(new File(stage, Ab2Core.INDEX_NAME)))) throw indexChanged();
            }
            if (target == null) throw new IOException("The game's save file was not found in the picked folder.");
            try (InputStream in = new FileInputStream(s); OutputStream out = ctx.getContentResolver().openOutputStream(target.getUri(), "wt")) { copy(in, out); }
        }
    }

    // ----- Root or Shizuku: run shell commands ------------------------------------------
    public interface Runner { int run(String cmd, StringBuilder out) throws Exception; }

    public static class Shell extends Access {
        private final Runner runner;
        private final String label;

        public Shell(String label, Runner runner) { this.label = label; this.runner = runner; }

        public String name() { return label; }

        private void sh(String cmd) throws Exception {
            StringBuilder out = new StringBuilder();
            int code = runner.run(cmd, out);
            if (code != 0) throw new IOException("Command failed (" + code + "): " + out.toString().trim());
        }

        public void pull(File stage) throws Exception {
            clean(stage);
            String s = stage.getAbsolutePath();
            sh("mkdir -p '" + s + "' && cp -f '" + SRC + "'/* '" + s + "'/ && chmod -R 666 '" + s + "'/*");
        }

        public void push(File stage) throws Exception {
            File sv = findSave(stage);
            if (sv == null) throw new IOException("Nothing to install: the staging save is missing.");
            String n = sv.getName();
            StringBuilder cmpOut = new StringBuilder();
            if (runner.run("cmp -s '" + SRC + "/" + Ab2Core.INDEX_NAME + "' '" + stage.getAbsolutePath() + "/" + Ab2Core.INDEX_NAME + "'", cmpOut) == 1)
                throw indexChanged();
            // 'cat >' overwrites the existing file in place, so its owner and permissions stay as the game made them
            sh("am force-stop " + PKG + "; cat '" + stage.getAbsolutePath() + "/" + n + "' > '" + SRC + "/" + n + "'");
        }
    }

    // ----- The "rename trick" (Android 11+, no root): needs "All files access" ----------------
    /**
     * Android blocks apps from opening Android/data by its NAME. While that folder is renamed, it is an ordinary
     * folder, so an app with "All files access" can read and write the game's save inside it. The folder is
     * renamed back straight afterwards, even when something goes wrong in between. Found by a user (Icey) who did
     * it by hand with two file managers. The whole window is a few milliseconds (two renames and a copy of ~200 KB).
     *
     * Safety net: a marker file is written (in the app's own folder) before the first rename and removed after the
     * last one. If the app is killed in between, the next start sees the marker or the 'data_ab2_tmp' folder and
     * renames it back by itself.
     */
    public static class Rename extends Access {
        static File BASE = new File("/storage/emulated/0/Android");
        /** set by the app; a tiny file that exists only while the folder has its other name */
        public static File marker = null;
        static final String DATA = "data";
        static final String TMP = "data_ab2_tmp";

        public String name() { return "Rename trick"; }

        /** True when the app has "All files access". */
        public static boolean allowed() {
            return android.os.Build.VERSION.SDK_INT >= 30 && android.os.Environment.isExternalStorageManager();
        }

        private static java.util.List<String> names() {
            String[] n = BASE.list();
            return n == null ? new java.util.ArrayList<String>() : java.util.Arrays.asList(n);
        }

        /** True when an earlier run left the folder renamed, so the game's data is hidden from every app. */
        public static boolean stuck() { return names().contains(TMP); }

        private static void mv(String from, String to) throws IOException {
            try {
                android.system.Os.rename(new File(BASE, from).getPath(), new File(BASE, to).getPath());
            } catch (android.system.ErrnoException e) {
                throw new IOException(e.getMessage());
            }
        }

        private static void mark(boolean on) {
            if (marker == null) return;
            try {
                if (on) { File p = marker.getParentFile(); if (p != null) p.mkdirs(); if (!marker.exists()) marker.createNewFile(); }
                else marker.delete();
            } catch (IOException ignored) { }
        }

        private static String fixHelp() {
            return "Open a file manager (for example ES File Explorer), go to Internal storage > Android and rename the folder '"
                    + TMP + "' back to 'data'. Until then, other apps may not find their data.";
        }

        /** Puts the folder back. Safe to call any time. Returns true if it had to put it back. */
        public static boolean repair() throws IOException {
            java.util.List<String> n = names();
            if (!n.contains(TMP)) { mark(false); return false; }
            if (n.contains(DATA)) throw new IOException("Both 'data' and '" + TMP + "' exist. " + fixHelp());
            mv(TMP, DATA);
            mark(false);
            return true;
        }

        private interface Job { void run(File saveDir) throws Exception; }

        private void whileRenamed(Job job) throws Exception {
            if (!allowed()) throw new IOException("This phone has not given the app 'All files access'. Press the rename-trick button and allow it.");
            repair();
            long t0 = System.nanoTime();
            mark(true);
            mv(DATA, TMP);
            Throwable failure = null;
            try {
                job.run(new File(new File(BASE, TMP), PKG + "/files/save"));
            } catch (Throwable e) {
                failure = e;
            }
            IOException backFailed = null;
            for (int attempt = 0; attempt < 5; attempt++) {      // a few quick retries: something may be touching the folder for a moment
                try { mv(TMP, DATA); backFailed = null; break; }
                catch (IOException back) { backFailed = back; try { Thread.sleep(20); } catch (InterruptedException ignored) { } }
            }
            lastMs = (System.nanoTime() - t0) / 1_000_000L;
            if (backFailed != null)
                throw new IOException("IMPORTANT: the 'data' folder could not be renamed back (" + backFailed.getMessage() + "). " + fixHelp());
            mark(false);
            if (failure instanceof Exception) throw (Exception) failure;
            if (failure instanceof Error) throw (Error) failure;
        }

        public void pull(File stage) throws Exception {
            clean(stage);
            whileRenamed(dir -> {
                File[] fs = dir.listFiles();
                if (fs == null) throw new IOException("The game's save folder could not be read after the rename. Has the game been opened once?");
                for (File f : fs) if (f.isFile() && isWanted(f.getName())) copyFile(f, new File(stage, f.getName()));
            });
        }

        public void push(File stage) throws Exception {
            final File s = findSave(stage);
            if (s == null) throw new IOException("Nothing to install: the staging save is missing.");
            final byte[] mine = readAll(s);
            final byte[] myIndex = readAll(new File(stage, Ab2Core.INDEX_NAME));   // read before the window, so the window stays short
            whileRenamed(dir -> {
                File target = new File(dir, s.getName());
                if (!target.exists()) throw new IOException("The game's save file was not found in its folder.");
                File idx = new File(dir, Ab2Core.INDEX_NAME);
                if (idx.exists() && !same(readAll(idx), myIndex)) throw indexChanged();
                writeAll(target, mine);   // overwrites in place, so the game keeps its ownership of the file
                if (!same(readAll(target), mine)) throw new IOException("The save was written but did not read back the same. Restore a backup and try again.");
            });
        }
    }
}
