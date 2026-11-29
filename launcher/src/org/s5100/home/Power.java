package org.s5100.home;

import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;

/** Reboot / shutdown (granted because the launcher lives in /system/app). */
public final class Power {
    private Power() {}

    public static void reboot(Context c) {
        try {
            ((PowerManager) c.getSystemService(Context.POWER_SERVICE)).reboot(null);
        } catch (Exception e) {
            Sys.su("reboot");
        }
    }

    public static void shutdown(Context c) {
        try {
            Intent i = new Intent("android.intent.action.ACTION_REQUEST_SHUTDOWN");
            i.putExtra("android.intent.extra.KEY_CONFIRM", false);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception e) {
            Sys.su("reboot -p");
        }
    }
}
