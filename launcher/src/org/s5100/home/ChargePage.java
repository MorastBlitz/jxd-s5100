package org.s5100.home;

import android.content.Context;
import android.content.Intent;
import android.os.BatteryManager;
import android.os.SystemClock;
import android.view.KeyEvent;

import java.util.List;

/**
 * Shown after a boot that was triggered by plugging in the charger (the AXP209 powers the
 * device on by itself). Without a key press the device switches off again and keeps charging.
 */
public class ChargePage extends Page {
    static final int SECONDS = 20;
    static boolean checked;
    private long until;

    /** Called by the launcher on resume / every tick shortly after boot. */
    static void maybeShow(MainActivity act) {
        if (checked || SystemClock.elapsedRealtime() > 10 * 60 * 1000) { checked = true; return; }
        String src = Sys.read("/dev/s5100_bootsrc");            // "REG[0]=39", written by 90gametune
        if (src.length() == 0) return;                          // boot script not done yet: try again
        checked = true;
        try {
            int v = Integer.parseInt(src.substring(src.indexOf('=') + 1).trim(), 16);
            if ((v & 1) != 0 && plugged(act)) act.push(new ChargePage());
        } catch (Exception ignored) {}
    }

    static boolean plugged(Context c) {
        Intent i = BatteryPage.sticky(c);
        return i != null && i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
    }

    @Override public String title() { return "Lädt"; }

    @Override public String hint() { return "Beliebige Taste: Gerät bleibt an"; }

    @Override public int refreshMs() { return 1000; }

    /** The boot animation still covers the screen for a while: start counting only after it. */
    private static boolean bootAnimationDone() {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            String v = (String) sp.getMethod("get", String.class).invoke(null, "init.svc.bootanim");
            return !"running".equals(v);
        } catch (Exception e) {
            return true;
        }
    }

    @Override
    public boolean onKey(int code, KeyEvent ev) {
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) return false;
        act.pop();
        return true;
    }

    @Override
    public void build(List<Item> out) {
        if (until == 0 && bootAnimationDone()) until = System.currentTimeMillis() + SECONDS * 1000;
        long left = until == 0 ? SECONDS : (until - System.currentTimeMillis() + 999) / 1000;
        if (!plugged(act)) {            // cable pulled: the user wants to use it
            act.pop();
            return;
        }
        if (left <= 0) {
            Power.shutdown(act);
            out.add(Item.info("Schalte aus ...", null));
            return;
        }
        Intent i = BatteryPage.sticky(act);
        int lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0), scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int pct = scale > 0 ? lvl * 100 / scale : lvl;
        out.add(Item.info("Akku", pct + " %").bar(pct / 100f));
        out.add(Item.info("Status", BatteryPage.status(i.getIntExtra(BatteryManager.EXTRA_STATUS, 0))));
        out.add(Item.header("Durch das Ladegerät eingeschaltet"));
        out.add(Item.info("Schaltet aus in", left + " s"));
        out.add(Item.info("Es lädt ausgeschaltet weiter", null));
        out.add(Item.of("Jetzt ausschalten", null, new Item.Action() {
            @Override public void run() { Power.shutdown(act); }
        }));
    }
}
