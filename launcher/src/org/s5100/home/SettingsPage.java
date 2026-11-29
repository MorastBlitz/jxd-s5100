package org.s5100.home;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.PowerManager;

import java.util.List;

public class SettingsPage extends Page {
    private long confirmUntil;
    private String confirmWhat = "";

    @Override public String title() { return "Einstellungen"; }

    @Override public String hint() { return "A Öffnen   ◀▶ Ändern   B Zurück"; }

    @Override
    public void build(List<Item> out) {
        out.add(Item.header("Verbindungen"));
        out.add(Item.of("01 WLAN", WifiPage.summary(act), new Item.Action() {
            @Override public void run() { act.push(new WifiPage()); }
        }));
        out.add(Item.header("Bild & Ton"));
        out.add(Item.of("02 Anzeige, Ton & Standby", DisplayPage.summary(act), new Item.Action() {
            @Override public void run() { act.push(new DisplayPage()); }
        }));
        final AudioManager am = (AudioManager) act.getSystemService(Context.AUDIO_SERVICE);
        final int vmax = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        int v = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        out.add(Item.of("03 Lautstärke", v * 100 / vmax + " %", null).bar(v / (float) vmax).adjust(
            new Item.Action() { @Override public void run() { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0); } },
            new Item.Action() { @Override public void run() { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_PLAY_SOUND); } }));

        out.add(Item.header("Gerät"));
        out.add(Item.of("04 Datum & Uhrzeit", TimePage.summary(), new Item.Action() {
            @Override public void run() { act.push(new TimePage()); }
        }));
        out.add(Item.of("05 Leistung", Perf.NAMES[Perf.profile(act)], new Item.Action() {
            @Override public void run() { act.push(new PerformancePage()); }
        }));
        out.add(Item.of("06 Akku", BatteryPage.summary(act), new Item.Action() {
            @Override public void run() { act.push(new BatteryPage()); }
        }));
        out.add(Item.of("07 Tasten", null, new Item.Action() {
            @Override public void run() { act.push(new KeysPage()); }
        }));
        out.add(Item.of("08 Systeminfo", Sys.tempText(), new Item.Action() {
            @Override public void run() { act.push(new InfoPage()); }
        }));
        out.add(Item.of("09 Android-Einstellungen", null, new Item.Action() {
            @Override public void run() {
                act.start(new Intent().setComponent(new ComponentName("com.android.settings", "com.android.settings.Settings")));
            }
        }));

        out.add(Item.header("Energie"));
        out.add(Item.of(confirming("reboot") ? "10 Neustart? Nochmal A" : "10 Neustart", null, new Item.Action() {
            @Override public void run() { if (confirm("reboot")) reboot(); }
        }));
        out.add(Item.of(confirming("off") ? "11 Ausschalten? Nochmal A" : "11 Ausschalten", null, new Item.Action() {
            @Override public void run() { if (confirm("off")) shutdown(); }
        }));
    }

    private boolean confirming(String what) {
        return confirmWhat.equals(what) && System.currentTimeMillis() < confirmUntil;
    }

    /** First press arms, second press within 3 s confirms. */
    private boolean confirm(String what) {
        if (confirming(what)) return true;
        confirmWhat = what;
        confirmUntil = System.currentTimeMillis() + 3000;
        refresh();
        return false;
    }

    private void reboot() { Power.reboot(act); }

    private void shutdown() { Power.shutdown(act); }
}
