package org.s5100.home;

import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;

import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * A console: ROM folder on the SD card + file extensions + emulator to start.
 * Read from /mnt/sdcard/ROMS/systems.cfg (written with defaults if missing).
 */
public class GameSystem {
    public static final String ROMS = "/mnt/sdcard/ROMS";
    public static final String CFG = ROMS + "/systems.cfg";

    public String folder, name, component;
    public String[] exts;
    public boolean noFile;   // emulator cannot open a ROM directly, just start it

    static final String EMU = "org.s5100.emu/org.s5100.emu.EmuActivity";
    static final int CFG_VERSION = 2;

    private static final String DEFAULT_CFG =
        "# S5100 Home - Konsolen (version " + CFG_VERSION + ")\n"
        + "# Ordner | Anzeigename | Endungen | Emulator (paket/aktivitaet) | Optionen\n"
        + "# Optionen: nofile = Emulator nur starten, ROM dort selbst auswaehlen\n"
        + "Nintendo - Game Boy | Game Boy | gb,zip | " + EMU + " |\n"
        + "Nintendo - Game Boy Color | Game Boy Color | gbc,gb,zip | " + EMU + " |\n"
        + "Nintendo - Game Boy Advance | Game Boy Advance | gba,zip | " + EMU + " |\n"
        + "Nintendo - NES | NES | nes,zip | " + EMU + " |\n"
        + "Nintendo - SNES | Super Nintendo | smc,sfc,zip | " + EMU + " |\n"
        + "Sega - Mega Drive | Mega Drive | md,gen,bin,smd,zip | " + EMU + " |\n"
        + "Sega - Master System | Master System | sms,zip | " + EMU + " |\n"
        + "Sega - Game Gear | Game Gear | gg,zip | " + EMU + " |\n";

    public static List<GameSystem> load() {
        File f = new File(CFG);
        boolean outdated = f.exists() && !Sys.readAll(CFG).contains("(version " + CFG_VERSION + ")");
        if ((!f.exists() || outdated) && new File(ROMS).isDirectory()) {
            try {
                FileWriter w = new FileWriter(f);
                w.write(DEFAULT_CFG);
                w.close();
            } catch (Exception ignored) {}
        }
        String txt = f.exists() ? Sys.readAll(CFG) : DEFAULT_CFG;
        ArrayList<GameSystem> out = new ArrayList<GameSystem>();
        for (String line : txt.split("\n")) {
            line = line.trim();
            if (line.length() == 0 || line.startsWith("#")) continue;
            String[] p = line.split("\\|", -1);
            if (p.length < 3) continue;
            GameSystem s = new GameSystem();
            s.folder = p[0].trim();
            s.name = p[1].trim();
            s.exts = p[2].trim().toLowerCase(Locale.US).split("\\s*,\\s*");
            s.component = p.length > 3 ? p[3].trim() : "";
            s.noFile = p.length > 4 && p[4].contains("nofile");
            out.add(s);
        }
        return out;
    }

    public File dir() { return new File(ROMS, folder); }

    /** Tile icon (assets/icons/sys_*.png) from the folder name. */
    public String icon() {
        String f = folder.toLowerCase(Locale.US);
        if (f.contains("advance")) return "sys_gba";
        if (f.contains("color")) return "sys_gbc";
        if (f.contains("game boy")) return "sys_gb";
        if (f.contains("snes") || f.contains("super nintendo")) return "sys_snes";
        if (f.contains("nes") || f.contains("famicom")) return "sys_nes";
        if (f.contains("game gear")) return "sys_gg";
        if (f.contains("master system")) return "sys_sms";
        if (f.contains("mega drive") || f.contains("genesis")) return "sys_md";
        return "gamepad";
    }

    public List<File> games() {
        ArrayList<File> res = new ArrayList<File>();
        File[] all = dir().listFiles();
        if (all == null) return res;
        for (File f : all) {
            if (!f.isFile()) continue;
            String n = f.getName().toLowerCase(Locale.US);
            for (String e : exts) {
                if (e.length() > 0 && n.endsWith("." + e)) { res.add(f); break; }
            }
        }
        Collections.sort(res, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        return res;
    }

    public boolean hasEmulator() { return component != null && component.contains("/"); }

    public Intent intentFor(File rom) {
        Intent i;
        if (noFile || rom == null) {
            i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_LAUNCHER);
        } else {
            i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(Uri.fromFile(rom), "application/octet-stream");
        }
        if (hasEmulator()) i.setComponent(ComponentName.unflattenFromString(component));
        return i;
    }

    public static String title(File f) {
        String n = f.getName();
        int dot = n.lastIndexOf('.');
        return dot > 0 ? n.substring(0, dot) : n;
    }

    static List<String> list(String... a) { return Arrays.asList(a); }
}
