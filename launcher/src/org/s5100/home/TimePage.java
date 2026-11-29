package org.s5100.home;

import android.app.AlarmManager;
import android.content.Context;
import android.provider.Settings;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Date, time and time zone. Needs SET_TIME / SET_TIME_ZONE (system app). */
public class TimePage extends Page {
    static final String[] ZONES = {
        "Europe/Berlin", "Europe/London", "Europe/Lisbon", "Europe/Helsinki", "Europe/Moscow",
        "America/New_York", "America/Chicago", "America/Los_Angeles", "Asia/Tokyo", "Australia/Sydney", "UTC"
    };
    private volatile String syncState;

    @Override public String title() { return "Datum & Uhrzeit"; }

    @Override public String hint() { return "◀▶ Ändern   A Ausführen   B Zurück"; }

    @Override public int refreshMs() { return 1000; }

    static String summary() {
        return new SimpleDateFormat("dd.MM.yyyy  HH:mm", Locale.GERMAN).format(new Date());
    }

    private boolean auto() {
        try { return Settings.System.getInt(act.getContentResolver(), Settings.System.AUTO_TIME) != 0; }
        catch (Exception e) { return false; }
    }

    private void setAuto(boolean on) {
        Settings.System.putInt(act.getContentResolver(), Settings.System.AUTO_TIME, on ? 1 : 0);
    }

    private AlarmManager am() { return (AlarmManager) act.getSystemService(Context.ALARM_SERVICE); }

    /** Shift the clock by one calendar field step; manual changes switch automatic time off. */
    private void shift(int field, int amount) {
        setAuto(false);
        Calendar c = Calendar.getInstance();
        c.add(field, amount);
        if (field == Calendar.MINUTE) c.set(Calendar.SECOND, 0);
        am().setTime(c.getTimeInMillis());
    }

    private Item.Action step(final int field, final int amount) {
        return new Item.Action() { @Override public void run() { shift(field, amount); } };
    }

    @Override
    public void build(List<Item> out) {
        Date now = new Date();
        out.add(Item.info("Uhrzeit", new SimpleDateFormat("HH:mm:ss", Locale.GERMAN).format(now)));
        out.add(Item.info("Datum", new SimpleDateFormat("EEEE, dd.MM.yyyy", Locale.GERMAN).format(now)));

        out.add(Item.header("Internet-Zeit"));
        final boolean auto = auto();
        Item.Action toggle = new Item.Action() { @Override public void run() { setAuto(!auto); } };
        out.add(Item.of("Automatisch (WLAN)", auto ? "An" : "Aus", toggle).adjust(toggle, toggle));
        out.add(Item.of("Jetzt synchronisieren", syncState != null ? syncState : "", new Item.Action() {
            @Override public void run() { syncNow(); }
        }));

        out.add(Item.header("Von Hand stellen"));
        out.add(Item.of("Stunde", new SimpleDateFormat("HH", Locale.GERMAN).format(now), null)
            .adjust(step(Calendar.HOUR_OF_DAY, -1), step(Calendar.HOUR_OF_DAY, 1)));
        out.add(Item.of("Minute", new SimpleDateFormat("mm", Locale.GERMAN).format(now), null)
            .adjust(step(Calendar.MINUTE, -1), step(Calendar.MINUTE, 1)));
        out.add(Item.of("Tag", new SimpleDateFormat("dd", Locale.GERMAN).format(now), null)
            .adjust(step(Calendar.DAY_OF_MONTH, -1), step(Calendar.DAY_OF_MONTH, 1)));
        out.add(Item.of("Monat", new SimpleDateFormat("MM", Locale.GERMAN).format(now), null)
            .adjust(step(Calendar.MONTH, -1), step(Calendar.MONTH, 1)));
        out.add(Item.of("Jahr", new SimpleDateFormat("yyyy", Locale.GERMAN).format(now), null)
            .adjust(step(Calendar.YEAR, -1), step(Calendar.YEAR, 1)));

        out.add(Item.header("Zeitzone"));
        String tz = TimeZone.getDefault().getID();
        int idx = 0;
        for (int i = 0; i < ZONES.length; i++) if (ZONES[i].equals(tz)) idx = i;
        final int cur = idx;
        out.add(Item.of("Zeitzone", tz.replace('_', ' '), null).adjust(
            new Item.Action() { @Override public void run() { setZone((cur + ZONES.length - 1) % ZONES.length); } },
            new Item.Action() { @Override public void run() { setZone((cur + 1) % ZONES.length); } }));
    }

    private void setZone(int i) {
        am().setTimeZone(ZONES[i]);
        TimeZone.setDefault(TimeZone.getTimeZone(ZONES[i]));
    }

    private void syncNow() {
        syncState = "Frage Zeitserver...";
        refresh();
        new Thread(new Runnable() {
            @Override public void run() {
                long t = sntp("pool.ntp.org");
                if (t > 0) {
                    am().setTime(t);
                    syncState = "OK";
                } else {
                    syncState = "Fehler - WLAN verbunden?";
                }
            }
        }).start();
    }

    /** Minimal SNTP client (RFC 4330). Returns current time in ms, or -1. */
    static long sntp(String host) {
        DatagramSocket s = null;
        try {
            s = new DatagramSocket();
            s.setSoTimeout(5000);
            byte[] b = new byte[48];
            b[0] = 0x1b;   // LI 0, version 3, mode 3 (client)
            InetAddress addr = InetAddress.getByName(host);
            long t0 = System.currentTimeMillis();
            s.send(new DatagramPacket(b, b.length, addr, 123));
            DatagramPacket resp = new DatagramPacket(b, b.length);
            s.receive(resp);
            long t3 = System.currentTimeMillis();
            long secs = ((b[40] & 0xffL) << 24) | ((b[41] & 0xffL) << 16) | ((b[42] & 0xffL) << 8) | (b[43] & 0xffL);
            long frac = ((b[44] & 0xffL) << 24) | ((b[45] & 0xffL) << 16) | ((b[46] & 0xffL) << 8) | (b[47] & 0xffL);
            long server = (secs - 2208988800L) * 1000 + frac * 1000 / 0x100000000L;
            return server + (t3 - t0) / 2;
        } catch (Exception e) {
            return -1;
        } finally {
            if (s != null) s.close();
        }
    }
}
