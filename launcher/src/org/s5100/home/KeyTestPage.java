package org.s5100.home;

import android.view.KeyEvent;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Key test: shows every key that is pressed, with Android code and kernel scancode. */
public class KeyTestPage extends Page {
    private final LinkedHashMap<String, String> seen = new LinkedHashMap<String, String>();
    private String last = "-";
    private long lastB;

    @Override public String title() { return "Tastentest"; }

    @Override public String hint() { return "Tasten drücken zum Testen   2x B Zurück"; }

    @Override
    public boolean onKey(int code, KeyEvent ev) {
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) return false;
        if (code == KeyEvent.KEYCODE_BUTTON_B || code == KeyEvent.KEYCODE_BACK) {
            long now = System.currentTimeMillis();
            if (now - lastB < 800) { act.pop(); return true; }
            lastB = now;
        }
        String name = KeyEvent.keyCodeToString(code).replace("KEYCODE_", "");
        last = name;
        seen.put(name, "Code " + code + " / Scan " + ev.getScanCode());
        refresh();
        return true;
    }

    @Override
    public void build(List<Item> out) {
        out.add(Item.info("Zuletzt gedrückt", last));
        out.add(Item.header("Erkannte Tasten"));
        if (seen.isEmpty()) out.add(Item.info("Noch keine - bitte alle Tasten nacheinander drücken", null));
        for (Map.Entry<String, String> e : seen.entrySet()) out.add(Item.info(e.getKey(), e.getValue()));
    }
}
