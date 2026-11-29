package org.s5100.emu;

import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Core options for the pause menu. Values are stored per game ("g.<rom>.<key>")
 * with a per-core default ("o.<core>.<key>"); the game value wins.
 * For Gambatte the two colour options are merged into one "Farbe" row.
 */
final class CoreOptions {
    static final class Opt {
        String key, desc, def, cur;
        final List<String> vals = new ArrayList<String>(), labels = new ArrayList<String>();
        int index() { int i = vals.indexOf(cur); return i < 0 ? 0 : i; }
        String label() { return labels.isEmpty() ? cur : labels.get(index()); }
    }

    static final String COLOR = "s5100_color";            // synthetic row (Gambatte)
    static final String GB_COLORIZE = "gambatte_gb_colorization";
    static final String GB_PALETTE = "gambatte_gb_internal_palette";

    /** German names for the options that matter most; others keep the core's English text. */
    static final Map<String, String> DE = new HashMap<String, String>();
    static {
        DE.put("gambatte_gb_hwmode", "Hardware (Neu laden)");
        DE.put("gambatte_gbc_color_correction", "Farbkorrektur");
        DE.put("gambatte_gbc_color_correction_mode", "Korrekturart");
        DE.put("gambatte_gbc_frontlight_position", "Displaylicht");
        DE.put("gambatte_dark_filter_level", "Dunkelfilter");
        DE.put("gambatte_mix_frames", "Bildmischung (LCD-Nachleuchten)");
        DE.put("gpsp_bios", "BIOS");
        DE.put("gpsp_frameskip", "Frameskip");
        DE.put("snes9x_2005_frameskip", "Frameskip");
        DE.put("picodrive_region", "Region");
        DE.put("picodrive_input1", "Controller");
        DE.put("fceumm_palette", "Farbpalette");
        DE.put("fceumm_region", "Region");
        DE.put("fceumm_sndquality", "Tonqualität");
    }

    final String core, game;
    final SharedPreferences prefs;
    final List<Opt> list = new ArrayList<Opt>();
    final Map<String, Opt> byKey = new HashMap<String, Opt>();

    CoreOptions(SharedPreferences p, String core, String game) { prefs = p; this.core = core; this.game = game; }

    /** Saved values -> native, before the core is loaded. */
    void presetAll() {
        for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
            String k = e.getKey();
            String pre = "o." + core + ".";
            if (k.startsWith(pre)) Native.presetOption(k.substring(pre.length()), String.valueOf(e.getValue()));
        }
        String gp = "g." + game + ".";
        for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {     // game values after core values: they win
            String k = e.getKey();
            if (k.startsWith(gp)) Native.presetOption(k.substring(gp.length()), String.valueOf(e.getValue()));
        }
    }

    /** Read the core's options (after load). */
    void refresh() {
        list.clear();
        byKey.clear();
        String[] raw = Native.options();
        if (raw == null) return;
        for (String line : raw) {
            String[] f = line.split("\t", -1);
            if (f.length < 5) continue;
            Opt o = new Opt();
            o.key = f[0];
            o.desc = DE.containsKey(o.key) ? DE.get(o.key) : f[1];
            o.def = f[2];
            o.cur = f[3];
            for (String vl : f[4].split("\u001e")) {
                String[] p = vl.split("\u001f", -1);
                o.vals.add(p[0]);
                o.labels.add(p.length > 1 ? p[1] : p[0]);
            }
            byKey.put(o.key, o);
        }
        if (byKey.containsKey(GB_COLORIZE) && byKey.containsKey(GB_PALETTE)) list.add(colorRow());
        if (byKey.containsKey("gambatte_gb_hwmode")) list.add(byKey.get("gambatte_gb_hwmode"));
        for (String line : raw) {
            String k = line.split("\t", 2)[0];
            if (k.equals(GB_COLORIZE) || k.equals(GB_PALETTE) || k.equals("gambatte_gb_hwmode")) continue;
            if (k.startsWith("gambatte_gb_palette_twb64") || k.startsWith("gambatte_gb_palette_pixelshift")) continue;
            Opt o = byKey.get(k);
            if (o != null && o.vals.size() > 1) list.add(o);
        }
    }

    /** Gambatte: one list "Automatisch / SGB / Graustufen / every built-in palette". */
    private Opt colorRow() {
        Opt c = new Opt();
        c.key = COLOR;
        c.desc = "Farbe";
        add(c, "auto|", "Automatisch (wie GBC)");
        add(c, "SGB|", "Super Game Boy (vom Spiel)");
        add(c, "GBC|", "GBC-Palette (vom Spiel)");
        add(c, "disabled|", "Aus (Graustufen)");
        for (String p : byKey.get(GB_PALETTE).vals) {
            if (p.startsWith("TWB64 - Pack") || p.startsWith("PixelShift - Pack")) continue;   // need sub-options
            String label = p.equals("GB - DMG") ? "Klassisch grün (DMG)"
                : p.equals("GB - Pocket") ? "Pocket grau"
                : p.equals("GB - Light") ? "Game Boy Light" : p;
            add(c, "internal|" + p, label);
        }
        String col = byKey.get(GB_COLORIZE).cur, pal = byKey.get(GB_PALETTE).cur;
        c.cur = col.equals("internal") ? "internal|" + pal : col + "|";
        if (!c.vals.contains(c.cur)) c.cur = c.vals.get(0);
        return c;
    }

    private static void add(Opt o, String v, String l) { o.vals.add(v); o.labels.add(l); }

    /** Step the value, apply it live and store it (per game or for all games of this core). */
    void step(Opt o, int d, boolean forGame) {
        int n = o.vals.size();
        if (n == 0) return;
        o.cur = o.vals.get(((o.index() + d) % n + n) % n);
        if (o.key.equals(COLOR)) {
            String[] p = o.cur.split("\\|", -1);
            set(GB_COLORIZE, p[0], forGame);
            if (p[0].equals("internal")) set(GB_PALETTE, p[1], forGame);
        } else {
            set(o.key, o.cur, forGame);
        }
    }

    private void set(String key, String value, boolean forGame) {
        Native.setOption(key, value);
        SharedPreferences.Editor e = prefs.edit();
        if (forGame) e.putString("g." + game + "." + key, value);
        else { e.putString("o." + core + "." + key, value); e.remove("g." + game + "." + key); }
        e.commit();
    }

    /** Remove this game's own values (it then follows the core default again). */
    void resetGame() {
        SharedPreferences.Editor e = prefs.edit();
        for (String k : prefs.getAll().keySet()) if (k.startsWith("g." + game + ".")) e.remove(k);
        e.commit();
    }
}
