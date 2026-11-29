package org.s5100.home;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Buttons: key test and per-app touch mapping. */
public class KeysPage extends Page {
    private final ArrayList<String[]> apps = new ArrayList<String[]>();   // {label, package}

    @Override public String title() { return "Tasten"; }

    @Override
    public void onShow() {
        apps.clear();
        PackageManager pm = act.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        ArrayList<String> seen = new ArrayList<String>();
        for (ResolveInfo ri : pm.queryIntentActivities(i, 0)) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(act.getPackageName()) || seen.contains(pkg)) continue;
            seen.add(pkg);
            apps.add(new String[] {String.valueOf(ri.loadLabel(pm)), pkg});
        }
        Collections.sort(apps, new Comparator<String[]>() {
            @Override public int compare(String[] a, String[] b) { return a[0].compareToIgnoreCase(b[0]); }
        });
    }

    @Override
    public void build(List<Item> out) {
        out.add(Item.of("Tastentest", null, new Item.Action() {
            @Override public void run() { act.push(new KeyTestPage()); }
        }));
        out.add(Item.header("Touch-Belegung pro App"));
        out.add(Item.info("Tasten tippen auf den Bildschirm, nur in dieser App", null));
        for (final String[] a : apps) {
            TouchMap m = TouchMap.load(act, a[1]);
            String v = m.active() ? TouchMap.MODES[m.mode] + " (" + m.mappedCount() + ")" : "Aus";
            out.add(Item.of(a[0], v, new Item.Action() {
                @Override public void run() { act.push(new TouchAppPage(a[0], a[1])); }
            }).raw());
        }
    }
}
