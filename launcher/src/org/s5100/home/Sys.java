package org.s5100.home;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.InputStreamReader;

/** Small helpers for sysfs/proc access and root commands. */
public final class Sys {
    private Sys() {}

    public static final String CPU = "/sys/devices/system/cpu/cpu0/cpufreq/";

    public static String read(String path) {
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(path), 512);
            String l = r.readLine();
            return l == null ? "" : l.trim();
        } catch (Exception e) {
            return "";
        } finally {
            if (r != null) try { r.close(); } catch (Exception ignored) {}
        }
    }

    public static String readAll(String path) {
        StringBuilder sb = new StringBuilder();
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(path), 2048);
            String l;
            while ((l = r.readLine()) != null) sb.append(l).append('\n');
        } catch (Exception ignored) {
        } finally {
            if (r != null) try { r.close(); } catch (Exception ignored) {}
        }
        return sb.toString();
    }

    public static long readLong(String path, long def) {
        try { return Long.parseLong(read(path)); } catch (Exception e) { return def; }
    }

    /** Write directly (no root; files are made writable by 90gametune). */
    public static boolean write(String path, String value) {
        FileWriter w = null;
        try {
            w = new FileWriter(path);
            w.write(value);
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            if (w != null) try { w.close(); } catch (Exception ignored) {}
        }
    }

    public static boolean su(String cmd) {
        try {
            Process p = Runtime.getRuntime().exec(new String[] {"su", "-c", cmd});
            return p.waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    public static String exec(String cmd) {
        try {
            Process p = Runtime.getRuntime().exec(new String[] {"sh", "-c", cmd});
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            StringBuilder sb = new StringBuilder();
            String l;
            while ((l = r.readLine()) != null) sb.append(l).append('\n');
            p.waitFor();
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    /** Value of "Key : value" lines in /proc files. */
    public static String procField(String file, String key) {
        for (String l : readAll(file).split("\n")) {
            int c = l.indexOf(':');
            if (c > 0 && l.substring(0, c).trim().equalsIgnoreCase(key)) return l.substring(c + 1).trim();
        }
        return "";
    }

    public static long meminfoKb(String key) {
        String v = procField("/proc/meminfo", key).replace("kB", "").trim();
        try { return Long.parseLong(v); } catch (Exception e) { return 0; }
    }

    public static String mhz(long khz) {
        return khz <= 0 ? "?" : (khz / 1000) + " MHz";
    }

    public static String size(long bytes) {
        if (bytes >= 1L << 30) return String.format("%.1f GB", bytes / (double) (1L << 30));
        if (bytes >= 1L << 20) return (bytes >> 20) + " MB";
        return (bytes >> 10) + " KB";
    }

    public static boolean exists(String p) { return new File(p).exists(); }

    /**
     * Die temperature of the AXP209 power chip in degrees C, or NaN.
     * 90gametune publishes the raw registers 0x5e/0x5f to /dev/s5100_pmic every 10 s
     * ("REG[5e]=88 REG[5f]=7"); AXP209: T = raw12 * 0.1 - 144.7.
     */
    public static float pmicTemp() {
        File f = new File("/dev/s5100_pmic");
        if (!f.exists() || System.currentTimeMillis() - f.lastModified() > 60000) return Float.NaN;
        try {
            String[] p = read(f.getPath()).split(" ");
            int h = Integer.parseInt(p[0].substring(p[0].indexOf('=') + 1), 16);
            int l = Integer.parseInt(p[1].substring(p[1].indexOf('=') + 1), 16);
            int raw = (h << 4) | (l & 0x0f);
            return raw * 0.1f - 144.7f;
        } catch (Exception e) {
            return Float.NaN;
        }
    }

    public static String tempText() {
        float t = pmicTemp();
        return Float.isNaN(t) ? "?" : String.format(java.util.Locale.GERMAN, "%.1f \u00B0C", t);
    }
}
