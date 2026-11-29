package org.s5100.home;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Action menu of the file manager (opened with Y). */
public class FileActionsPage extends Page {
    private final FilesPage fp;
    private final File current;
    private long confirmUntil;

    FileActionsPage(FilesPage fp, File current) { this.fp = fp; this.current = current; }

    @Override public String title() { return "Aktionen"; }

    @Override public String hint() { return "A Ausführen   ◀▶ Ändern   B Zurück"; }

    private void back() { act.pop(); }

    @Override
    public void build(List<Item> out) {
        final List<File> t = fp.targets(current);
        String what = t.isEmpty() ? "" : t.size() == 1 ? t.get(0).getName() : t.size() + " Einträge";
        out.add(Item.header(t.isEmpty() ? "Nichts ausgewählt" : what));
        if (!t.isEmpty()) {
            out.add(Item.of("Kopieren", null, new Item.Action() {
                @Override public void run() { setClip(t, false); }
            }));
            out.add(Item.of("Ausschneiden", null, new Item.Action() {
                @Override public void run() { setClip(t, true); }
            }));
            boolean confirm = System.currentTimeMillis() < confirmUntil;
            out.add(Item.of(confirm ? "Löschen? Nochmal A" : "Löschen", null, new Item.Action() {
                @Override public void run() { delete(t); }
            }));
            if (t.size() == 1) {
                out.add(Item.of("Umbenennen", null, new Item.Action() {
                    @Override public void run() { rename(t.get(0)); }
                }));
                out.add(Item.of("Größe", null, new Item.Action() {
                    @Override public void run() {
                        act.toast(t.get(0).getName() + ": " + FileOps.size(FileOps.totalSize(t.get(0))));
                    }
                }));
            }
        }
        out.add(Item.header("Dieser Ordner"));
        if (!FileOps.clip.isEmpty()) {
            out.add(Item.of("Einfügen", FileOps.clip.size() + (FileOps.clipMove ? " verschieben" : " kopieren"),
                new Item.Action() { @Override public void run() { paste(); } }));
        }
        out.add(Item.of("Neuer Ordner", null, new Item.Action() {
            @Override public void run() { newFolder(); }
        }));
        out.add(Item.of("Suchen", null, new Item.Action() {
            @Override public void run() { search(); }
        }));
        out.add(Item.of(fp.markedCount() > 0 ? "Markierung aufheben" : "Alle markieren", null, new Item.Action() {
            @Override public void run() { fp.markAll(fp.markedCount() == 0); back(); }
        }));
        out.add(Item.of("Sortieren nach", FilesPage.SORTS[FilesPage.sort], null).adjust(
            new Item.Action() { @Override public void run() { FilesPage.sort = (FilesPage.sort + 2) % 3; fp.load(); } },
            new Item.Action() { @Override public void run() { FilesPage.sort = (FilesPage.sort + 1) % 3; fp.load(); } }));
    }

    private void setClip(List<File> t, boolean move) {
        FileOps.clip.clear();
        FileOps.clip.addAll(t);
        FileOps.clipMove = move;
        fp.clearMarks();
        act.toast(t.size() + (move ? " zum Verschieben" : " zum Kopieren") + " gemerkt - im Zielordner Y > Einfügen");
        back();
    }

    private void paste() {
        final File dst = fp.dir;
        final ArrayList<File> src = new ArrayList<File>(FileOps.clip);
        final boolean move = FileOps.clipMove;
        if (move) FileOps.clip.clear();
        back();
        FilesPage.runJob(act, move ? "Verschiebe" : "Kopiere", new FilesPage.Job() {
            @Override public void run(FileOps.Progress p) throws Exception {
                for (File f : src) {
                    if (move && f.getParentFile() != null && f.getParentFile().equals(dst)) continue;
                    File target = FileOps.freeName(dst, f.getName());
                    if (move) FileOps.move(f, target, p);
                    else FileOps.copy(f, target, p);
                }
            }
        }, src.size() + (move ? " verschoben" : " kopiert"));
    }

    private void delete(final List<File> t) {
        if (System.currentTimeMillis() >= confirmUntil) {
            confirmUntil = System.currentTimeMillis() + 3000;
            refresh();
            return;
        }
        fp.clearMarks();
        FileOps.clip.removeAll(t);
        back();
        FilesPage.runJob(act, "Lösche", new FilesPage.Job() {
            @Override public void run(FileOps.Progress p) throws Exception {
                for (File f : t) FileOps.delete(f, p);
            }
        }, t.size() + " gelöscht");
    }

    private void rename(final File f) {
        FilesPage.askText(act, "Umbenennen", f.getName(), new FilesPage.TextCallback() {
            @Override public void done(String n) {
                if (!FilesPage.validName(n)) { act.toast("Ungültiger Name"); return; }
                File t = new File(f.getParentFile(), n);
                if (t.exists()) { act.toast("Name existiert schon"); return; }
                if (!f.renameTo(t)) act.toast("Umbenennen fehlgeschlagen");
                fp.clearMarks();
                back();
            }
        });
    }

    private void newFolder() {
        FilesPage.askText(act, "Neuer Ordner", "", new FilesPage.TextCallback() {
            @Override public void done(String n) {
                if (!FilesPage.validName(n)) { act.toast("Ungültiger Name"); return; }
                if (!new File(fp.dir, n).mkdir()) act.toast("Ordner nicht anlegbar");
                back();
            }
        });
    }

    private void search() {
        FilesPage.askText(act, "Suchen in " + fp.dir.getName(), "", new FilesPage.TextCallback() {
            @Override public void done(String q) {
                ArrayList<File> res = new ArrayList<File>();
                FileOps.search(fp.dir, q, res, 500);
                act.pop();
                act.push(new SearchResultsPage(q, res));
            }
        });
    }
}
