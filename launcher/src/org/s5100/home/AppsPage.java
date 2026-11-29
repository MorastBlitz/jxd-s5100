package org.s5100.home;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** All launchable apps. */
public class AppsPage extends Page {
    private static class App { String label; ComponentName cn; }
    private final ArrayList<App> apps = new ArrayList<App>();

    @Override public String title() { return "Alle Apps"; }

    @Override
    public void onShow() {
        apps.clear();
        PackageManager pm = act.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(i, 0)) {
            if (ri.activityInfo.packageName.equals(act.getPackageName())) continue;
            App a = new App();
            a.label = String.valueOf(ri.loadLabel(pm));
            a.cn = new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name);
            apps.add(a);
        }
        Collections.sort(apps, new Comparator<App>() {
            @Override public int compare(App x, App y) { return x.label.compareToIgnoreCase(y.label); }
        });
    }

    @Override
    public void build(List<Item> out) {
        for (final App a : apps) {
            out.add(Item.of(a.label, null, new Item.Action() {
                @Override public void run() {
                    Intent i = new Intent(Intent.ACTION_MAIN);
                    i.addCategory(Intent.CATEGORY_LAUNCHER);
                    i.setComponent(a.cn);
                    i.addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                    TouchMap.applyFor(act, a.cn.getPackageName());
                    act.start(i);
                }
            }).raw());
        }
    }
}
