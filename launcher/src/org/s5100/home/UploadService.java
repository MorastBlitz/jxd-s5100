package org.s5100.home;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.net.wifi.WifiManager;
import android.os.IBinder;
import android.os.PowerManager;

/** Keeps the upload web server, WLAN and CPU awake while it is switched on. */
public class UploadService extends Service {
    static volatile WebServer server;
    static volatile String error;
    private WifiManager.WifiLock wifiLock;
    private PowerManager.WakeLock wakeLock;

    public static boolean isOn() { return server != null && server.running(); }

    public static void start(Context c) { c.startService(new Intent(c, UploadService.class)); }

    public static void stop(Context c) { c.stopService(new Intent(c, UploadService.class)); }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (server == null) {
            try {
                WebServer s = new WebServer(this);
                s.start();
                server = s;
                error = null;
                wifiLock = ((WifiManager) getSystemService(WIFI_SERVICE)).createWifiLock(WifiManager.WIFI_MODE_FULL, "s5100-upload");
                wifiLock.acquire();
                wakeLock = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "s5100-upload");
                wakeLock.acquire();
            } catch (Exception e) {
                error = e.getMessage();
                stopSelf();
            }
        }
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        if (server != null) server.stop();
        server = null;
        if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
