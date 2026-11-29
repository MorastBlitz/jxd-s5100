package org.s5100.emu;

import java.util.Locale;

/** File extension -> libretro core (library name in lib/armeabi-v7a/lib<core>.so). */
final class Cores {
    private Cores() {}

    static String forExtension(String name) {
        String n = name.toLowerCase(Locale.US);
        int dot = n.lastIndexOf('.');
        String e = dot >= 0 ? n.substring(dot + 1) : "";
        if (e.equals("gb") || e.equals("gbc") || e.equals("sgb")) return "gambatte";
        if (e.equals("gba") || e.equals("agb")) return "gpsp";
        if (e.equals("nes") || e.equals("fds") || e.equals("unf") || e.equals("unif")) return "fceumm";
        if (e.equals("smc") || e.equals("sfc") || e.equals("swc") || e.equals("fig")) return "snes9x2005";
        if (e.equals("md") || e.equals("gen") || e.equals("smd") || e.equals("bin") || e.equals("sms")
            || e.equals("gg") || e.equals("sg") || e.equals("32x")) return "picodrive";
        return null;
    }

    static String displayName(String core) {
        if ("gambatte".equals(core)) return "Game Boy";
        if ("gpsp".equals(core)) return "Game Boy Advance";
        if ("fceumm".equals(core)) return "NES";
        if ("snes9x2005".equals(core)) return "Super Nintendo";
        if ("picodrive".equals(core)) return "Sega";
        if ("scummvm".equals(core)) return "ScummVM";
        return core;
    }
}
