package org.s5100.home;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.EditText;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/**
 * File manager for ROMs: browse, mark (X), action menu (Y): copy, cut, paste,
 * rename, delete, new folder, search, sort. dir == null shows the storage roots.
 */
public class FilesPage extends Page {
    static final String[][] ROOTS = {
        {"SD-Karte", "/mnt/sdcard"}, {"ROMs", GameSystem.ROMS}, {"Interner Flash", "/mnt/flash"}
    };
    static final String[] SORTS = {"Name", "Größe", "Datum"};
    static int sort = 0;

    // background job (one at a time, shared by all pages)
    static volatile String busy;
    static volatile boolean cancel;
    static volatile String lastResult;

    final File dir;
    private final HashSet<File> marked = new HashSet<File>();
    private File[] entries = new File[0];

    FilesPage(File dir) { this.dir = dir; }

    @Override public String title() {
        if (dir == null) return "Dateien";
        String p = dir.getAbsolutePath();
        for (String[] r : ROOTS) if (p.startsWith(r[1]) && !r[1].equals(GameSystem.ROMS)) {
            return (r[0].startsWith("SD") ? "SD" : "Flash") + ":" + (p.length() > r[1].length() ? p.substring(r[1].length()) : "/");
        }
        return p;
    }

    @Override public String hint() {
        if (busy != null) return busy + "   B Abbrechen";
        if (dir == null) return "A Öffnen   B Zurück";
        return "A Öffnen   X Markieren   Y Aktionen   B Zurück";
    }

    @Override public int refreshMs() { return busy != null || lastResult != null ? 500 : 0; }

    @Override public void onShow() { load(); }

    void load() {
        if (dir == null) return;
        File[] k = dir.listFiles();
        ArrayList<File> vis = new ArrayList<File>();
        if (k != null) for (File f : k) if (!f.getName().startsWith(".")) vis.add(f);   // hide system dot-folders
        entries = vis.toArray(new File[vis.size()]);
        Arrays.sort(entries, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
                if (sort == 1 && a.isFile()) return Long.valueOf(b.length()).compareTo(a.length());
                if (sort == 2) return Long.valueOf(b.lastModified()).compareTo(a.lastModified());
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        // forget marks of files that no longer exist
        HashSet<File> keep = new HashSet<File>(Arrays.asList(entries));
        marked.retainAll(keep);
    }

    @Override
    public void build(List<Item> out) {
        if (lastResult != null) {
            act.toast(lastResult);
            lastResult = null;
            load();
        }
        if (dir == null) {
            for (final String[] r : ROOTS) {
                final File f = new File(r[1]);
                if (!f.isDirectory()) continue;
                out.add(Item.of(r[0], r[1], new Item.Action() {
                    @Override public void run() { act.push(new FilesPage(f)); }
                }).raw());
            }
            return;
        }
        if (entries.length == 0) out.add(Item.info("(leer)", null));
        SimpleDateFormat df = new SimpleDateFormat("dd.MM.yy", Locale.GERMAN);
        for (final File f : entries) {
            boolean m = marked.contains(f);
            String label = (m ? "■ " : "  ") + f.getName() + (f.isDirectory() ? "/" : "");
            String val = f.isDirectory() ? "" : sort == 2 ? df.format(new Date(f.lastModified())) : FileOps.size(f.length());
            Item it = Item.of(label, val, new Item.Action() {
                @Override public void run() {
                    if (f.isDirectory()) act.push(new FilesPage(f));
                    else act.toast(f.getName() + "  " + FileOps.size(f.length()));
                }
            }).raw();
            it.tag = f;
            out.add(it);
        }
    }

    @Override
    public boolean onKey(int code, KeyEvent ev) {
        if (busy != null && (code == KeyEvent.KEYCODE_BUTTON_B || code == KeyEvent.KEYCODE_BACK)) {
            cancel = true;
            return true;
        }
        if (dir == null) return false;
        Item it = act.currentItem();
        File f = it != null && it.tag instanceof File ? (File) it.tag : null;
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_X:
                if (f != null) { if (!marked.remove(f)) marked.add(f); refresh(); }
                return true;
            case KeyEvent.KEYCODE_BUTTON_Y:
            case KeyEvent.KEYCODE_SPACE:
            case KeyEvent.KEYCODE_BUTTON_SELECT:
                if (busy == null) act.push(new FileActionsPage(this, f));
                return true;
        }
        return false;
    }

    /** Marked files, or the selected one if nothing is marked. */
    List<File> targets(File current) {
        ArrayList<File> t = new ArrayList<File>(marked);
        if (t.isEmpty() && current != null) t.add(current);
        Collections.sort(t);
        return t;
    }

    void markAll(boolean on) {
        marked.clear();
        if (on) marked.addAll(Arrays.asList(entries));
    }

    int markedCount() { return marked.size(); }

    void clearMarks() { marked.clear(); }

    // ---------------------------------------------------------------- jobs

    interface Job { void run(FileOps.Progress p) throws Exception; }

    static void runJob(final MainActivity act, final String title, final Job job, final String done) {
        busy = title;
        cancel = false;
        act.refresh();
        new Thread(new Runnable() {
            @Override public void run() {
                String res = done;
                try {
                    job.run(new FileOps.Progress() {
                        @Override public void update(String what) { busy = title + ": " + what; }
                        @Override public boolean cancelled() { return cancel; }
                    });
                } catch (Exception e) {
                    res = "Fehler: " + e.getMessage();
                }
                busy = null;
                lastResult = res;
            }
        }).start();
    }

    // ---------------------------------------------------------------- text input

    interface TextCallback { void done(String text); }

    static void askText(MainActivity act, String title, String initial, final TextCallback cb) {
        final EditText et = new EditText(act);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        et.setSingleLine(true);
        et.setText(initial);
        et.selectAll();
        AlertDialog d = new AlertDialog.Builder(act)
            .setTitle(title)
            .setView(et)
            .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface di, int w) {
                    String t = et.getText().toString().trim();
                    if (t.length() > 0) cb.done(t);
                }
            })
            .setNegativeButton("Abbrechen", null)
            .create();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        d.show();
    }

    static boolean validName(String n) {
        return n.length() > 0 && !n.contains("/") && !n.equals(".") && !n.equals("..");
    }
}
