package org.s5100.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;

/**
 * Colours tuned for the S5100's TN panel: one saturated colour on pure black,
 * selection is inverted, no grey mid-tones (they vanish at an angle).
 * Look follows the PocketCHIP console (phosphor green, bold monospace).
 */
public final class Theme {
    private Theme() {}

    public static final String[] NAMES = {"Grün", "Bernstein", "Weiß", "Cyan"};
    private static final int[] COLORS = {
        Color.rgb(0x33, 0xff, 0x33), Color.rgb(0xff, 0xb0, 0x00), Color.WHITE, Color.rgb(0x40, 0xe8, 0xe8)
    };
    public static final String[] SIZES = {"Normal", "Groß"};

    public static int fg = COLORS[0];
    public static final int bg = Color.BLACK;
    public static int scheme = 0;
    public static boolean big = false;
    public static Typeface font = Typeface.MONOSPACE;

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("theme", Context.MODE_PRIVATE);
    }

    public static void load(Context c) {
        scheme = Math.max(0, Math.min(COLORS.length - 1, prefs(c).getInt("scheme", 0)));
        big = prefs(c).getBoolean("big", false);
        fg = COLORS[scheme];
        try {
            font = Typeface.createFromAsset(c.getAssets(), "fonts/DejaVuSansMono-Bold.ttf");
        } catch (Exception e) {
            font = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
        }
    }

    public static void setScheme(Context c, int s) {
        prefs(c).edit().putInt("scheme", (s + COLORS.length) % COLORS.length).commit();
        load(c);
    }

    public static void setBig(Context c, boolean b) {
        prefs(c).edit().putBoolean("big", b).commit();
        load(c);
    }

    /** Text size in sp for list rows. */
    public static float rowSp() { return big ? 24 : 20; }
    public static float smallSp() { return big ? 17 : 15; }
    public static float titleSp() { return big ? 26 : 23; }
}
