package org.s5100.home;

import android.content.ContentResolver;
import android.content.Context;
import android.media.AudioManager;
import android.os.BatteryManager;
import android.provider.Settings;
import android.view.WindowManager;

import java.util.List;

/** Brightness, volume, screen timeout and standby behaviour. */
public class DisplayPage extends Page {
    static final int[] TIMEOUTS = {15000, 30000, 60000, 120000, 300000, 600000, 1800000, Integer.MAX_VALUE};
    static final String[] TIMEOUT_NAMES = {"15 Sek.", "30 Sek.", "1 Min.", "2 Min.", "5 Min.", "10 Min.", "30 Min.", "Nie"};
    static final String[] WIFI_SLEEP = {"Ausschalten", "Nur am Netzteil an", "Immer an"};

    @Override public String title() { return "Anzeige, Ton & Standby"; }

    @Override public String hint() { return "◀▶ Ändern   B Zurück"; }

    private ContentResolver cr() { return act.getContentResolver(); }

    private int getInt(String key, int def) {
        try { return Settings.System.getInt(cr(), key); } catch (Exception e) { return def; }
    }

    static String summary(Context c) {
        int t;
        try { t = Settings.System.getInt(c.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT); }
        catch (Exception e) { t = 60000; }
        return "Standby " + TIMEOUT_NAMES[timeoutIndex(t)];
    }

    static int timeoutIndex(int ms) {
        for (int i = 0; i < TIMEOUTS.length; i++) if (ms <= TIMEOUTS[i]) return i;
        return TIMEOUTS.length - 1;
    }

    @Override
    public void build(List<Item> out) {
        // ---- picture
        out.add(Item.header("Bildschirm"));
        final int b = getInt(Settings.System.SCREEN_BRIGHTNESS, 128);
        out.add(Item.of("Helligkeit", b * 100 / 255 + " %", null).bar(b / 255f).adjust(
            new Item.Action() { @Override public void run() { setBrightness(b - 25); } },
            new Item.Action() { @Override public void run() { setBrightness(b + 25); } }));

        final int ti = timeoutIndex(getInt(Settings.System.SCREEN_OFF_TIMEOUT, 60000));
        out.add(Item.of("Standby nach", TIMEOUT_NAMES[ti], null).adjust(
            new Item.Action() { @Override public void run() { setTimeout(Math.max(0, ti - 1)); } },
            new Item.Action() { @Override public void run() { setTimeout(Math.min(TIMEOUTS.length - 1, ti + 1)); } }));

        final boolean stayOn = getInt(Settings.System.STAY_ON_WHILE_PLUGGED_IN, 0) != 0;
        Item.Action toggleStay = new Item.Action() {
            @Override public void run() {
                Settings.System.putInt(cr(), Settings.System.STAY_ON_WHILE_PLUGGED_IN,
                    stayOn ? 0 : (BatteryManager.BATTERY_PLUGGED_AC | BatteryManager.BATTERY_PLUGGED_USB));
            }
        };
        out.add(Item.of("Beim Laden wach bleiben", stayOn ? "Ja" : "Nein", toggleStay).adjust(toggleStay, toggleStay));

        out.add(Item.of("Farbe", Theme.NAMES[Theme.scheme], null).adjust(
            new Item.Action() { @Override public void run() { Theme.setScheme(act, Theme.scheme - 1); act.applyTheme(); } },
            new Item.Action() { @Override public void run() { Theme.setScheme(act, Theme.scheme + 1); act.applyTheme(); } }));
        Item.Action toggleBig = new Item.Action() {
            @Override public void run() { Theme.setBig(act, !Theme.big); act.applyTheme(); }
        };
        out.add(Item.of("Schriftgröße", Theme.SIZES[Theme.big ? 1 : 0], toggleBig).adjust(toggleBig, toggleBig));

        // ---- sound
        out.add(Item.header("Ton"));
        final AudioManager am = (AudioManager) act.getSystemService(Context.AUDIO_SERVICE);
        addVolume(out, am, AudioManager.STREAM_MUSIC, "Lautstärke Spiele/Medien");
        addVolume(out, am, AudioManager.STREAM_SYSTEM, "Lautstärke System");
        final boolean clicks = getInt(Settings.System.SOUND_EFFECTS_ENABLED, 1) != 0;
        Item.Action toggleClicks = new Item.Action() {
            @Override public void run() {
                Settings.System.putInt(cr(), Settings.System.SOUND_EFFECTS_ENABLED, clicks ? 0 : 1);
                if (clicks) am.unloadSoundEffects(); else am.loadSoundEffects();
            }
        };
        out.add(Item.of("Tastentöne", clicks ? "An" : "Aus", toggleClicks).adjust(toggleClicks, toggleClicks));

        // ---- standby
        out.add(Item.header("Standby"));
        final int ws = Math.max(0, Math.min(2, getInt(Settings.System.WIFI_SLEEP_POLICY, 0)));
        out.add(Item.of("WLAN im Standby", WIFI_SLEEP[ws], null).adjust(
            new Item.Action() { @Override public void run() { Settings.System.putInt(cr(), Settings.System.WIFI_SLEEP_POLICY, (ws + 2) % 3); } },
            new Item.Action() { @Override public void run() { Settings.System.putInt(cr(), Settings.System.WIFI_SLEEP_POLICY, (ws + 1) % 3); } }));
    }

    private void addVolume(List<Item> out, final AudioManager am, final int stream, String label) {
        int max = Math.max(1, am.getStreamMaxVolume(stream));
        int v = am.getStreamVolume(stream);
        out.add(Item.of(label, v * 100 / max + " %", null).bar(v / (float) max).adjust(
            new Item.Action() { @Override public void run() { am.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, 0); } },
            new Item.Action() { @Override public void run() { am.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, AudioManager.FLAG_PLAY_SOUND); } }));
    }

    static String bar(int v, int max) {
        int n = Math.round(v * 10f / max);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 10; i++) sb.append(i < n ? '█' : '░');
        return sb.toString();
    }

    private void setTimeout(int idx) {
        Settings.System.putInt(cr(), Settings.System.SCREEN_OFF_TIMEOUT, TIMEOUTS[idx]);
    }

    private void setBrightness(int b) {
        b = Math.max(20, Math.min(255, b));
        Settings.System.putInt(cr(), Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
        Settings.System.putInt(cr(), Settings.System.SCREEN_BRIGHTNESS, b);
        WindowManager.LayoutParams lp = act.getWindow().getAttributes();
        lp.screenBrightness = b / 255f;
        act.getWindow().setAttributes(lp);
    }
}
