package org.s5100.home;

import android.content.Intent;

import java.util.List;

public class TouchAppPage extends Page {
    private final String label, pkg;

    TouchAppPage(String label, String pkg) { this.label = label; this.pkg = pkg; }

    @Override public String title() { return "Belegung: " + label; }

    @Override public String hint() { return "◀▶ Ändern   A Öffnen   B Zurück"; }

    @Override
    public void build(List<Item> out) {
        final TouchMap m = TouchMap.load(act, pkg);
        Item.Action prev = new Item.Action() { @Override public void run() { setMode(m, (m.mode + 2) % 3); } };
        Item.Action next = new Item.Action() { @Override public void run() { setMode(m, (m.mode + 1) % 3); } };
        out.add(Item.of("Modus", TouchMap.MODES[m.mode], null).adjust(prev, next));
        if (!m.active()) return;
        out.add(Item.of("Positionen festlegen", m.mappedCount() + " von " + m.keyCount() + " gesetzt", new Item.Action() {
            @Override public void run() {
                act.start(new Intent(act, MapEditorActivity.class).putExtra("pkg", pkg).putExtra("label", label));
            }
        }));
        if (m.mode == 2) {
            out.add(Item.of("Joystick-Radius", m.radius() + " px", null).adjust(
                new Item.Action() { @Override public void run() { m.setRadius(m.radius() - 10); m.save(act, pkg); } },
                new Item.Action() { @Override public void run() { m.setRadius(m.radius() + 10); m.save(act, pkg); } }));
        }
        out.add(Item.of("App mit Belegung starten", null, new Item.Action() {
            @Override public void run() {
                Intent i = act.getPackageManager().getLaunchIntentForPackage(pkg);
                if (i == null) { act.toast("App nicht gefunden"); return; }
                TouchMap.applyFor(act, pkg);
                act.start(i);
            }
        }));
        out.add(Item.of("Belegung löschen", null, new Item.Action() {
            @Override public void run() {
                TouchMap n = new TouchMap();
                n.save(act, pkg);
                act.toast("Belegung gelöscht");
            }
        }));
        out.add(Item.header("Hinweis"));
        out.add(Item.info("Belegte Tasten tippen nur noch, Home/Zurück gehen immer", null));
    }

    private void setMode(TouchMap m, int mode) {
        if (mode != m.mode) m.p = new int[16];   // layouts differ between the modes
        m.mode = mode;
        if (mode == 2 && m.p[2] == 0) m.p[2] = 60;
        m.save(act, pkg);
    }
}
