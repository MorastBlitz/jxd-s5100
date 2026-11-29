package org.s5100.home;

import android.content.Context;
import android.content.SharedPreferences;

/** CPU profiles. Needs the cpufreq files to be writable (see 90gametune) or su. */
public final class Perf {
    private Perf() {}

    public static final String[] NAMES = {"Sparsam", "Ausgewogen", "Maximal"};
    public static final int SAVE = 0, BALANCED = 1, MAX = 2;

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("perf", Context.MODE_PRIVATE);
    }

    public static int profile(Context c) { return prefs(c).getInt("profile", BALANCED); }

    public static boolean gameBoost(Context c) { return prefs(c).getBoolean("boost", true); }

    public static void setProfile(Context c, int p) {
        prefs(c).edit().putInt("profile", p).commit();
        apply(p);
    }

    public static void setGameBoost(Context c, boolean b) {
        prefs(c).edit().putBoolean("boost", b).commit();
    }

    /** Restore the user's profile (called whenever the launcher is in front). */
    public static void restore(Context c) {
        int want = profile(c);
        if (!String.valueOf(minFor(want)).equals(Sys.read(Sys.CPU + "scaling_min_freq"))
                || !String.valueOf(maxFor(want)).equals(Sys.read(Sys.CPU + "scaling_max_freq"))) {
            apply(want);
        }
    }

    /** Called right before an emulator is started. */
    public static void beforeGame(Context c) {
        if (gameBoost(c)) apply(MAX);
    }

    private static int minFor(int p) { return p == MAX ? 1000000 : 350000; }

    private static int maxFor(int p) { return p == SAVE ? 600000 : 1000000; }

    /**
     * The governor stays "ondemand" (switching it would recreate its sysfs files
     * and lose the write permission); profiles only move the frequency range.
     */
    public static void apply(int p) {
        int min = minFor(p), max = maxFor(p);
        long curMax = Sys.readLong(Sys.CPU + "scaling_max_freq", 1000000);
        if (min > curMax) {   // raise max first, otherwise min > max is rejected
            Sys.write(Sys.CPU + "scaling_max_freq", String.valueOf(max));
            Sys.write(Sys.CPU + "scaling_min_freq", String.valueOf(min));
        } else {
            Sys.write(Sys.CPU + "scaling_min_freq", String.valueOf(min));
            Sys.write(Sys.CPU + "scaling_max_freq", String.valueOf(max));
        }
    }
}
