package org.s5100.home;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;

import java.util.List;

public class BatteryPage extends Page {
    private static final String PS = "/sys/class/power_supply/";

    @Override public String title() { return "Akku"; }

    @Override public int refreshMs() { return 2000; }

    static Intent sticky(Context c) {
        return c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    }

    static String summary(Context c) {
        Intent i = sticky(c);
        if (i == null) return "";
        int lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        return (scale > 0 ? lvl * 100 / scale : lvl) + " %  " + status(i.getIntExtra(BatteryManager.EXTRA_STATUS, 0));
    }

    static String status(int s) {
        switch (s) {
            case BatteryManager.BATTERY_STATUS_CHARGING: return "lädt";
            case BatteryManager.BATTERY_STATUS_FULL: return "voll";
            case BatteryManager.BATTERY_STATUS_DISCHARGING:
            case BatteryManager.BATTERY_STATUS_NOT_CHARGING: return "entlädt";
            default: return "";
        }
    }

    static String health(int h) {
        switch (h) {
            case BatteryManager.BATTERY_HEALTH_GOOD: return "Gut";
            case BatteryManager.BATTERY_HEALTH_OVERHEAT: return "Überhitzt";
            case BatteryManager.BATTERY_HEALTH_DEAD: return "Defekt";
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE: return "Überspannung";
            default: return "Unbekannt";
        }
    }

    @Override
    public void build(List<Item> out) {
        Intent i = sticky(act);
        if (i == null) { out.add(Item.info("Keine Akkudaten", null)); return; }
        int lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        out.add(Item.info("Ladestand", (scale > 0 ? lvl * 100 / scale : lvl) + " %"));
        out.add(Item.info("Status", status(i.getIntExtra(BatteryManager.EXTRA_STATUS, 0))));
        String src = "1".equals(Sys.read(PS + "ac/online")) ? "Netzteil"
            : "1".equals(Sys.read(PS + "usb/online")) ? "USB" : "Akku";
        out.add(Item.info("Stromquelle", src));

        long uv = Sys.readLong(PS + "battery/voltage_now", -1);
        out.add(Item.info("Spannung", uv > 0 ? String.format("%.2f V", uv / 1e6) : "?"));
        long ua = Sys.readLong(PS + "battery/current_now", -1);
        out.add(Item.info("Strom", ua >= 0 ? (ua / 1000) + " mA" : "?"));
        // the battery driver reports a fixed 30.0 degrees; show the power chip's real sensor instead
        out.add(Item.info("Temperatur Ladechip", Sys.tempText()));
        out.add(Item.info("Zustand", health(i.getIntExtra(BatteryManager.EXTRA_HEALTH, 0))));
        String tech = i.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
        if (tech != null) out.add(Item.info("Technologie", tech));
    }
}
