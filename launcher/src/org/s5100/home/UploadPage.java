package org.s5100.home;

import android.content.Context;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;

import java.util.List;

/** ROM upload via web browser (like the PocketCHIP's UPLOAD). */
public class UploadPage extends Page {
    @Override public String title() { return "Upload"; }

    @Override public String hint() { return "A Ein/Aus   B Zurück"; }

    @Override public int refreshMs() { return 1000; }

    static String ip(Context c) {
        WifiManager wm = (WifiManager) c.getSystemService(Context.WIFI_SERVICE);
        WifiInfo wi = wm != null && wm.isWifiEnabled() ? wm.getConnectionInfo() : null;
        return wi != null && wi.getIpAddress() != 0 ? WifiPage.ip(wi.getIpAddress()) : null;
    }

    @Override
    public void build(List<Item> out) {
        final boolean on = UploadService.isOn();
        String ip = ip(act);
        out.add(Item.of("Upload-Server", on ? "An" : "Aus", new Item.Action() {
            @Override public void run() {
                if (on) UploadService.stop(act);
                else UploadService.start(act);
            }
        }));
        if (UploadService.error != null) out.add(Item.info("Fehler", UploadService.error));
        if (ip == null) {
            out.add(Item.info("Kein WLAN verbunden", "Einstellungen > 01 WLAN"));
            return;
        }
        if (!on) {
            out.add(Item.info("Server ist aus", null));
            return;
        }
        WebServer s = UploadService.server;
        out.add(Item.header("Im Browser am PC öffnen"));
        out.add(Item.info("Adresse", "http://" + ip + ":" + WebServer.PORT).raw());
        out.add(Item.info("PIN", s != null ? s.pin() : "-"));
        if (s != null && s.lastAction.length() > 0) out.add(Item.info("Zuletzt", s.lastAction).raw());
        out.add(Item.header("Hinweis"));
        out.add(Item.info("Nur im Heimnetz nutzen, danach ausschalten", null));
        out.add(Item.info("Ordner: ROMS auf der SD-Karte", null));
    }
}
