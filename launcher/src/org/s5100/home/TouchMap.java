package org.s5100.home;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Key -> touch mapping of the S5100 kernel driver (matrix_key).
 * The driver takes 17 numbers in /sys/devices/platform/matrix_key.0/key
 * (decoded from the kernel's store function):
 *   [0]      mode: 0 off, 1 single points, 2 d-pad as joystick
 *   mode 1:  A(x,y) B(x,y) X(x,y) Y(x,y) UP(x,y) RIGHT(x,y) DOWN(x,y) LEFT(x,y)
 *   mode 2:  joystick centre(x,y), radius, A(x,y) B(x,y) X(x,y) Y(x,y), rest unused
 * A point of (0,0) means "not mapped". While a mode is active the mapped buttons
 * send touches INSTEAD of key events, so the launcher switches it off when it is in front.
 */
public final class TouchMap {
    public static final String FILE = "/sys/devices/platform/matrix_key.0/key";
    public static final String[] MODES = {"Aus", "Tasten einzeln", "Steuerkreuz = Joystick"};
    public static final String[] KEYS1 = {"A", "B", "X", "Y", "▲", "▶", "▼", "◀"};
    public static final String[] KEYS2 = {"Joystick", "A", "B", "X", "Y"};

    public int mode;
    public int[] p = new int[16];   // values 1..16 of the driver

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("touchmap", Context.MODE_PRIVATE);
    }

    public static TouchMap load(Context c, String pkg) {
        TouchMap m = new TouchMap();
        String s = prefs(c).getString(pkg, null);
        if (s == null) return m;
        String[] v = s.trim().split(" ");
        try {
            m.mode = Integer.parseInt(v[0]);
            for (int i = 0; i < 16 && i + 1 < v.length; i++) m.p[i] = Integer.parseInt(v[i + 1]);
        } catch (Exception ignored) {}
        return m;
    }

    public void save(Context c, String pkg) {
        prefs(c).edit().putString(pkg, toString()).commit();
    }

    public boolean active() { return mode == 1 || mode == 2; }

    @Override public String toString() {
        StringBuilder sb = new StringBuilder().append(mode);
        for (int v : p) sb.append(' ').append(v);
        return sb.toString();
    }

    /** Point index i of the current mode -> offsets into p (x, y). */
    public int xIndex(int i) {
        if (mode == 2) return i == 0 ? 0 : 3 + (i - 1) * 2;
        return i * 2;
    }

    public int keyCount() { return mode == 2 ? KEYS2.length : KEYS1.length; }

    public String keyName(int i) { return mode == 2 ? KEYS2[i] : KEYS1[i]; }

    public int radius() { return mode == 2 ? p[2] : 0; }

    public void setRadius(int r) { if (mode == 2) p[2] = Math.max(20, Math.min(200, r)); }

    public int mappedCount() {
        int n = 0;
        for (int i = 0; i < keyCount(); i++) if (p[xIndex(i)] != 0 && p[xIndex(i) + 1] != 0) n++;
        return n;
    }

    /** Apply for the app that is about to start. */
    public static void applyFor(Context c, String pkg) {
        TouchMap m = load(c, pkg);
        if (m.active() && m.mappedCount() > 0) Sys.write(FILE, m.toString());
        else clear();
    }

    /** Back to normal key events (launcher in front). */
    public static void clear() {
        Sys.write(FILE, "0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0");
    }
}
