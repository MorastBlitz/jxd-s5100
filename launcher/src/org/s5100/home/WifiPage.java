package org.s5100.home;

import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.text.InputType;
import android.view.WindowManager;
import android.widget.EditText;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

public class WifiPage extends Page {
    private WifiManager wm;
    private long lastScan;

    private final BroadcastReceiver rx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { refresh(); }
    };

    @Override public String title() { return "WLAN"; }

    @Override public String hint() { return "A Verbinden   X Vergessen   B Zurück"; }

    @Override public int refreshMs() { return 2000; }

    static String summary(Context c) {
        WifiManager w = (WifiManager) c.getSystemService(Context.WIFI_SERVICE);
        if (w == null) return "nicht vorhanden";
        if (!w.isWifiEnabled()) return "Aus";
        WifiInfo i = w.getConnectionInfo();
        if (i != null && i.getNetworkId() != -1 && i.getSSID() != null) return unq(i.getSSID());
        return "An";
    }

    static String unq(String s) { return s == null ? "" : s.replace("\"", ""); }

    static String ip(int ip) {
        return (ip & 0xff) + "." + (ip >> 8 & 0xff) + "." + (ip >> 16 & 0xff) + "." + (ip >> 24 & 0xff);
    }

    @Override
    public void onShow() {
        wm = (WifiManager) act.getSystemService(Context.WIFI_SERVICE);
        IntentFilter f = new IntentFilter();
        f.addAction(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);
        f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        f.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        act.registerReceiver(rx, f);
        scan();
    }

    @Override
    public void onHide() {
        try { act.unregisterReceiver(rx); } catch (Exception ignored) {}
    }

    private void scan() {
        if (wm != null && wm.isWifiEnabled()) {
            wm.startScan();
            lastScan = System.currentTimeMillis();
        }
    }

    @Override
    public void build(List<Item> out) {
        if (wm == null) {
            out.add(Item.info("WLAN", "nicht vorhanden"));
            return;
        }
        if (System.currentTimeMillis() - lastScan > 15000) scan();

        int state = wm.getWifiState();
        String st = state == WifiManager.WIFI_STATE_ENABLED ? "An"
            : state == WifiManager.WIFI_STATE_ENABLING ? "Schaltet ein..."
            : state == WifiManager.WIFI_STATE_DISABLING ? "Schaltet aus..." : "Aus";
        out.add(Item.of("WLAN", st, new Item.Action() {
            @Override public void run() { wm.setWifiEnabled(!wm.isWifiEnabled()); }
        }));
        if (!wm.isWifiEnabled()) return;

        WifiInfo info = wm.getConnectionInfo();
        String current = info != null && info.getNetworkId() != -1 ? unq(info.getSSID()) : null;
        if (current != null) {
            out.add(Item.info("Verbunden mit", current));
            if (info.getIpAddress() != 0) out.add(Item.info("IP-Adresse", ip(info.getIpAddress())));
            out.add(Item.info("Signal / Rate", WifiManager.calculateSignalLevel(info.getRssi(), 5) * 25 + " %  /  "
                + info.getLinkSpeed() + " Mbit/s"));
        }

        // saved networks
        final List<WifiConfiguration> saved = wm.getConfiguredNetworks();
        HashSet<String> savedNames = new HashSet<String>();
        if (saved != null) for (WifiConfiguration c : saved) savedNames.add(unq(c.SSID));

        // scan results, strongest first, one entry per SSID
        List<ScanResult> res = wm.getScanResults();
        ArrayList<ScanResult> uniq = new ArrayList<ScanResult>();
        if (res != null) {
            Collections.sort(res, new Comparator<ScanResult>() {
                @Override public int compare(ScanResult a, ScanResult b) { return b.level - a.level; }
            });
            HashSet<String> seen = new HashSet<String>();
            for (ScanResult r : res) {
                if (r.SSID == null || r.SSID.length() == 0 || !seen.add(r.SSID)) continue;
                uniq.add(r);
            }
        }
        out.add(Item.header("Netzwerke in der Nähe"));
        if (uniq.isEmpty()) out.add(Item.info("Suche...", null));
        for (final ScanResult r : uniq) {
            final boolean secure = r.capabilities.contains("WEP") || r.capabilities.contains("PSK")
                || r.capabilities.contains("EAP");
            final boolean isSaved = savedNames.contains(r.SSID);
            int bars = WifiManager.calculateSignalLevel(r.level, 5);
            String val = (r.SSID.equals(current) ? "verbunden  " : isSaved ? "gespeichert  " : "")
                + (secure ? "gesichert" : "offen");
            Item it = Item.of(r.SSID, val, new Item.Action() {
                @Override public void run() { connect(r, secure, saved); }
            });
            it.bar(bars / 4f).raw();
            if (isSaved) it.x(new Item.Action() {
                @Override public void run() { forget(r.SSID, saved); }
            });
            out.add(it);
        }
    }

    private static String bars(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) sb.append(i < n ? '█' : '░');
        return sb.toString();
    }

    private void connect(ScanResult r, boolean secure, List<WifiConfiguration> saved) {
        if (saved != null) {
            for (WifiConfiguration c : saved) {
                if (unq(c.SSID).equals(r.SSID)) {
                    wm.enableNetwork(c.networkId, true);
                    wm.reconnect();
                    act.toast("Verbinde mit " + r.SSID);
                    return;
                }
            }
        }
        if (!secure) {
            WifiConfiguration c = new WifiConfiguration();
            c.SSID = "\"" + r.SSID + "\"";
            c.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
            join(c, r.SSID);
            return;
        }
        if (r.capabilities.contains("EAP")) {
            act.toast("Enterprise-WLAN bitte in den Android-Einstellungen einrichten");
            return;
        }
        askPassword(r);
    }

    private void askPassword(final ScanResult r) {
        final EditText pw = new EditText(act);
        pw.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        pw.setSingleLine(true);
        AlertDialog d = new AlertDialog.Builder(act)
            .setTitle("Passwort für " + r.SSID)
            .setView(pw)
            .setPositiveButton("Verbinden", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface di, int w) {
                    String p = pw.getText().toString();
                    WifiConfiguration c = new WifiConfiguration();
                    c.SSID = "\"" + r.SSID + "\"";
                    if (r.capabilities.contains("WEP")) {
                        c.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
                        c.allowedAuthAlgorithms.set(WifiConfiguration.AuthAlgorithm.OPEN);
                        c.allowedAuthAlgorithms.set(WifiConfiguration.AuthAlgorithm.SHARED);
                        c.wepKeys[0] = p.matches("[0-9A-Fa-f]{10}|[0-9A-Fa-f]{26}") ? p : "\"" + p + "\"";
                        c.wepTxKeyIndex = 0;
                    } else {
                        c.preSharedKey = "\"" + p + "\"";
                        c.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK);
                    }
                    join(c, r.SSID);
                }
            })
            .setNegativeButton("Abbrechen", null)
            .create();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        d.show();
    }

    private void join(WifiConfiguration c, String ssid) {
        int id = wm.addNetwork(c);
        if (id < 0) {
            act.toast("Netzwerk konnte nicht angelegt werden");
            return;
        }
        wm.saveConfiguration();
        wm.enableNetwork(id, true);
        wm.reconnect();
        act.toast("Verbinde mit " + ssid);
        refresh();
    }

    private void forget(String ssid, List<WifiConfiguration> saved) {
        if (saved == null) return;
        for (WifiConfiguration c : saved) {
            if (unq(c.SSID).equals(ssid)) wm.removeNetwork(c.networkId);
        }
        wm.saveConfiguration();
        act.toast(ssid + " vergessen");
    }
}
