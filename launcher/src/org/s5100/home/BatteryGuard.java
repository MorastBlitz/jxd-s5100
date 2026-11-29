package org.s5100.home;

import android.app.AlertDialog;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.IBinder;
import android.view.WindowManager;
import android.widget.Toast;

/**
 * Low-battery warnings. Replaces SystemUI's PowerUI, which is gone once
 * com.android.systemui is disabled. Runs in the background, also during games.
 */
public class BatteryGuard extends Service {
    private static final int[] LEVELS = {15, 10, 5};
    private int lastWarned = 101;
    private AlertDialog dialog;

    /** Starts the service at boot. */
    public static class Boot extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            c.startService(new Intent(c, BatteryGuard.class));
        }
    }

    private final BroadcastReceiver rx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            int lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int pct = scale > 0 ? lvl * 100 / scale : lvl;
            boolean plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            if (plugged || pct < 0) {
                lastWarned = 101;   // re-arm after charging
                if (dialog != null) { dialog.dismiss(); dialog = null; }
                return;
            }
            for (int t : LEVELS) {
                if (pct <= t && lastWarned > t) {
                    lastWarned = t;
                    warn(pct, t == 5);
                    break;
                }
            }
        }
    };

    private void warn(int pct, boolean critical) {
        String msg = "Akku schwach: " + pct + " %" + (critical ? "\nBitte jetzt speichern und laden." : "");
        if (!critical) {
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
            return;
        }
        try {
            if (dialog != null) dialog.dismiss();
            dialog = new AlertDialog.Builder(this)
                .setTitle("AKKU FAST LEER")
                .setMessage(msg)
                .setPositiveButton("OK", null)
                .create();
            dialog.getWindow().setType(WindowManager.LayoutParams.TYPE_SYSTEM_ALERT);
            dialog.show();
        } catch (Exception e) {
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        registerReceiver(rx, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    }

    @Override public int onStartCommand(Intent i, int flags, int id) { return START_STICKY; }

    @Override public void onDestroy() {
        try { unregisterReceiver(rx); } catch (Exception ignored) {}
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
