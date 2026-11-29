package org.s5100.home;

import android.content.Context;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.StatFs;
import android.os.SystemClock;

import java.util.List;

public class InfoPage extends Page {
    @Override public String title() { return "Systeminfo"; }

    @Override public int refreshMs() { return 2000; }

    private static String storage(String path) {
        try {
            StatFs s = new StatFs(path);
            long bs = s.getBlockSize();
            return Sys.size((long) s.getAvailableBlocks() * bs) + " frei von " + Sys.size((long) s.getBlockCount() * bs);
        } catch (Exception e) {
            return "nicht verfügbar";
        }
    }

    @Override
    public void build(List<Item> out) {
        out.add(Item.header("Gerät"));
        out.add(Item.info("Modell", "JXD S5100"));
        out.add(Item.info("Chip", Sys.procField("/proc/cpuinfo", "Hardware")));
        out.add(Item.info("CPU", "Cortex-A9, 1 Kern, NEON"));
        out.add(Item.info("CPU-Takt", Sys.mhz(Sys.readLong(Sys.CPU + "scaling_cur_freq", 0)) + " ("
            + Sys.read(Sys.CPU + "scaling_governor") + ")"));
        out.add(Item.info("Grafik", "Mali-400"));
        out.add(Item.info("Display", displaySize()));

        out.add(Item.header("Temperatur"));
        out.add(Item.info("Ladechip (AXP209)", Sys.tempText()));
        out.add(Item.info("CPU", "kein Sensor vorhanden"));

        out.add(Item.header("Speicher"));
        long total = Sys.meminfoKb("MemTotal");
        long avail = Sys.meminfoKb("MemFree") + Sys.meminfoKb("Cached") + Sys.meminfoKb("Buffers");
        out.add(Item.info("RAM", (avail / 1024) + " MB frei von " + (total / 1024) + " MB"));
        out.add(Item.info("Intern (Apps)", storage("/data")));
        out.add(Item.info("SD-Karte", storage("/mnt/sdcard")));
        out.add(Item.info("Flash", storage("/mnt/flash")));

        out.add(Item.header("Software"));
        out.add(Item.info("Android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"));
        out.add(Item.info("ROM", Build.DISPLAY));
        String k = Sys.read("/proc/version");
        out.add(Item.info("Kernel", k.length() > 20 ? k.split(" ")[2] : k));
        out.add(Item.info("Laufzeit", uptime()));

        out.add(Item.header("Versionen"));
        out.add(Item.info("S5100 Home", version(act.getPackageName())));
        out.add(Item.info("S5100 Emu", version("org.s5100.emu")));
        out.add(Item.info("Display-Synchronisation", vsyncStatus()));
        out.add(Item.info("Startskript", new java.io.File("/system/etc/init.d/90gametune").exists() ? "aktiv" : "fehlt"));
        out.add(Item.info("Kerne", "Gambatte, gpSP, FCEUmm, Snes9x 2005,"));
        out.add(Item.info("", "PicoDrive, ScummVM 2.9.1"));

        out.add(Item.header("Netzwerk"));
        WifiManager wm = (WifiManager) act.getSystemService(Context.WIFI_SERVICE);
        WifiInfo wi = wm != null ? wm.getConnectionInfo() : null;
        out.add(Item.info("IP-Adresse", wi != null && wi.getIpAddress() != 0 ? WifiPage.ip(wi.getIpAddress()) : "-"));
        out.add(Item.info("MAC", wi != null && wi.getMacAddress() != null ? wi.getMacAddress() : "-"));
    }

    /** Real panel size (DisplayMetrics still subtracts the removed system bar). */
    private String displaySize() {
        android.view.Display d = act.getWindowManager().getDefaultDisplay();
        try {
            int w = (Integer) android.view.Display.class.getMethod("getRawWidth").invoke(d);
            int h = (Integer) android.view.Display.class.getMethod("getRawHeight").invoke(d);
            return w + " x " + h;
        } catch (Exception e) {
            return d.getWidth() + " x " + d.getHeight();
        }
    }

    private String version(String pkg) {
        try {
            android.content.pm.PackageInfo pi = act.getPackageManager().getPackageInfo(pkg, 0);
            return pi.versionName + " (" + pi.versionCode + ")";
        } catch (Exception e) {
            return "nicht installiert";
        }
    }

    /** s5100-vsyncd writes "<frame start ms> <period ms> <n>" twice a second. */
    private static String vsyncStatus() {
        java.io.File f = new java.io.File("/dev/s5100_vsync");
        if (!f.exists()) return "aus";
        if (System.currentTimeMillis() - f.lastModified() > 5000) return "steht";
        try {
            String[] p = Sys.read(f.getPath()).split(" ");
            return String.format(java.util.Locale.GERMAN, "aktiv, %.2f Hz", 1000.0 / Double.parseDouble(p[1]));
        } catch (Exception e) {
            return "aktiv";
        }
    }

    private static String uptime() {
        long s = SystemClock.elapsedRealtime() / 1000;
        return String.format("%d:%02d h", s / 3600, (s / 60) % 60);
    }
}
