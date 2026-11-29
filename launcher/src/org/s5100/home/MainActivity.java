package org.s5100.home;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;

public class MainActivity extends Activity {
    private final ArrayList<Page> stack = new ArrayList<Page>();
    private final ArrayList<Item> items = new ArrayList<Item>();
    private final Handler handler = new Handler();
    private final HashMap<String, Bitmap> icons = new HashMap<String, Bitmap>();
    private int sel = 0;

    private LinearLayout root;
    private TextView titleView, statusView, hintView;
    private View lineTop, lineBottom;
    private ListView list;
    private TileGrid grid;
    private RowAdapter adapter;

    private static final String RULE = new String(new char[120]).replace('\0', '\u2500');
    private int batteryLevel = -1;
    private boolean charging;
    private float dp;

    private final BroadcastReceiver batteryRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            int lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            batteryLevel = scale > 0 ? lvl * 100 / scale : lvl;
            int st = i.getIntExtra(BatteryManager.EXTRA_STATUS, 0);
            charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
            updateStatus();
        }
    };

    /** SD card mounted after boot (the launcher starts earlier): reload the game tiles. */
    private final BroadcastReceiver mediaRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            Page p = top();
            if (p != null) { p.onShow(); refresh(); }
        }
    };

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            updateStatus();
            ChargePage.maybeShow(MainActivity.this);       // boot script may finish after us
            Page p = top();
            if (p != null && p.refreshMs() > 0) refresh();
            handler.postDelayed(this, 2000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        // the slide lock (no PIN) would sit invisibly in front without SystemUI: skip it
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
            | android.view.WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        Theme.load(this);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setPadding(px(14), px(6), px(14), px(4));
        titleView = text();
        statusView = text();
        statusView.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        top.addView(titleView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        top.addView(statusView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(top);

        lineTop = new View(this);
        root.addView(lineTop, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(2)));

        FrameLayout body = new FrameLayout(this);
        list = new ListView(this);
        list.setDivider(null);
        list.setSelector(android.R.color.transparent);
        list.setFocusable(false);
        list.setVerticalScrollBarEnabled(false);
        adapter = new RowAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View v, int pos, long id) {
                if (pos < items.size() && items.get(pos).selectable()) {
                    sel = pos;
                    activate();
                }
            }
        });
        grid = new TileGrid(this);
        body.addView(list, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        body.addView(grid, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        lineBottom = new View(this);
        root.addView(lineBottom, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(2)));
        hintView = text();
        hintView.setPadding(px(14), px(4), px(14), px(5));
        root.addView(hintView);

        setContentView(root);
        applyTheme();
        startService(new Intent(this, BatteryGuard.class));
        IntentFilter mf = new IntentFilter(Intent.ACTION_MEDIA_MOUNTED);
        mf.addDataScheme("file");
        registerReceiver(mediaRx, mf);
        push(new HomePage());
    }

    /** (Re)colour all fixed views; called after the theme changes. */
    public void applyTheme() {
        int fg = Theme.fg;
        root.setBackgroundColor(Theme.bg);
        list.setBackgroundColor(Theme.bg);
        list.setCacheColorHint(Theme.bg);
        lineTop.setBackgroundColor(fg);
        lineBottom.setBackgroundColor(fg);
        style(titleView, Theme.titleSp());
        style(statusView, Theme.smallSp() + 2);
        style(hintView, Theme.smallSp());
        icons.clear();
        if (adapter != null) adapter.notifyDataSetChanged();
        if (grid != null) grid.invalidate();
    }

    private void style(TextView t, float sp) {
        t.setTypeface(Theme.font);
        t.setTextColor(Theme.fg);
        t.setTextSize(sp);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // HOME pressed while we are already running: back to the start page
        while (stack.size() > 1) pop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        registerReceiver(batteryRx, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        Perf.restore(this);
        TouchMap.clear();
        ChargePage.maybeShow(this);
        Page p = top();
        if (p != null) p.onShow();
        refresh();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
        try { unregisterReceiver(batteryRx); } catch (Exception ignored) {}
        Page p = top();
        if (p != null) p.onHide();
    }

    // ---------------------------------------------------------------- pages

    Page top() { return stack.isEmpty() ? null : stack.get(stack.size() - 1); }

    public void push(Page p) {
        Page old = top();
        if (old != null) old.onHide();
        p.attach(this);
        stack.add(p);
        sel = -1;
        p.onShow();
        refresh();
    }

    public void pop() {
        if (stack.size() <= 1) return;
        Page p = stack.remove(stack.size() - 1);
        p.onHide();
        Page t = top();
        Object last = t.lastSel;   // read before refresh() overwrites it
        sel = last instanceof Integer ? (Integer) last : -1;
        t.onShow();
        refresh();
        if (last instanceof Integer) select((Integer) last);
    }

    public void refresh() {
        Page p = top();
        if (p == null) return;
        items.clear();
        p.build(items);
        titleView.setText(p.title().toUpperCase(Locale.GERMAN));
        hintView.setText(p.hint().toUpperCase(Locale.GERMAN));
        boolean g = p.grid();
        grid.setVisibility(g ? View.VISIBLE : View.GONE);
        list.setVisibility(g ? View.GONE : View.VISIBLE);
        if (sel < 0 || sel >= items.size() || !items.get(sel).selectable()) {
            select(firstSelectable(Math.max(0, Math.min(sel, items.size() - 1))));
        }
        adapter.notifyDataSetChanged();
        grid.invalidate();
    }

    private int firstSelectable(int from) {
        for (int i = from; i < items.size(); i++) if (items.get(i).selectable()) return i;
        for (int i = from - 1; i >= 0; i--) if (items.get(i).selectable()) return i;
        return -1;
    }

    private int lastSelectable() {
        for (int i = items.size() - 1; i >= 0; i--) if (items.get(i).selectable()) return i;
        return -1;
    }

    private void select(int i) {
        sel = i;
        Page p = top();
        if (p != null) p.lastSel = i;
        adapter.notifyDataSetChanged();
        grid.invalidate();
        if (i >= 0 && list.getVisibility() == View.VISIBLE) {
            int first = list.getFirstVisiblePosition();
            int last = list.getLastVisiblePosition();
            if (i <= first || i >= last) list.setSelectionFromTop(i, list.getHeight() / 3);
        }
    }

    private void move(int delta, boolean wrap) {
        if (items.isEmpty()) return;
        int step = delta > 0 ? 1 : -1;
        int remaining = Math.abs(delta);
        int i = sel, target = sel;
        while (remaining > 0) {
            i += step;
            if (i < 0 || i >= items.size()) break;
            if (items.get(i).selectable()) { target = i; remaining--; }
        }
        if (target == sel && wrap) target = step > 0 ? firstSelectable(0) : lastSelectable();
        select(target);
    }

    public Item currentItem() { return current(); }

    private Item current() {
        return sel >= 0 && sel < items.size() ? items.get(sel) : null;
    }

    private void activate() {
        Item it = current();
        if (it != null && it.onClick != null) it.onClick.run();
        else if (it != null && it.onRight != null) { it.onRight.run(); refresh(); }
    }

    // ---------------------------------------------------------------- keys

    @Override
    public boolean dispatchKeyEvent(KeyEvent ev) {
        int k = ev.getKeyCode();
        if (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN
                || k == KeyEvent.KEYCODE_POWER) {
            return super.dispatchKeyEvent(ev);
        }
        Page p = top();
        if (ev.getAction() != KeyEvent.ACTION_DOWN) {
            return k == KeyEvent.KEYCODE_MENU ? super.dispatchKeyEvent(ev) : true;
        }
        if (p != null && p.onKey(k, ev)) return true;
        boolean g = p != null && p.grid();
        int cols = grid.cols();
        Item it = current();
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP: move(g ? -cols : -1, !g); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: move(g ? cols : 1, !g); return true;
            case KeyEvent.KEYCODE_BUTTON_L1: move(-8, false); return true;
            case KeyEvent.KEYCODE_BUTTON_R1: move(8, false); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (g) move(-1, false);
                else if (it != null && it.onLeft != null) { it.onLeft.run(); refresh(); }
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (g) move(1, false);
                else if (it != null && it.onRight != null) { it.onRight.run(); refresh(); }
                return true;
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                activate();
                return true;
            case KeyEvent.KEYCODE_BUTTON_X:
                if (it != null && it.onX != null) { it.onX.run(); refresh(); }
                return true;
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_BACK:
                pop();
                return true;
            case KeyEvent.KEYCODE_SPACE:
            case KeyEvent.KEYCODE_BUTTON_SELECT:
                if (!(p instanceof SettingsPage)) push(new SettingsPage());
                return true;
        }
        return super.dispatchKeyEvent(ev);
    }

    // ---------------------------------------------------------------- status bar

    void updateStatus() {
        StringBuilder sb = new StringBuilder();
        WifiManager wm = (WifiManager) getSystemService(WIFI_SERVICE);
        if (wm != null && wm.isWifiEnabled()) {
            WifiInfo wi = wm.getConnectionInfo();
            sb.append(wi != null && wi.getNetworkId() != -1 ? "WLAN" : "WLAN -");
        } else {
            sb.append("WLAN AUS");
        }
        sb.append("  ");
        if (batteryLevel >= 0) sb.append(charging ? "+" : "").append(batteryLevel).append('%');
        sb.append("  ").append(new SimpleDateFormat("HH:mm").format(new Date()));
        statusView.setText(sb.toString());
    }

    // ---------------------------------------------------------------- helpers

    int px(float d) { return Math.round(d * dp); }

    TextView text() {
        TextView t = new TextView(this);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    static String label(Item it) {
        return it.raw ? it.label : it.label.toUpperCase(Locale.GERMAN);
    }

    Bitmap icon(String name) {
        Bitmap b = icons.get(name);
        if (b == null) {
            try {
                b = BitmapFactory.decodeStream(getAssets().open("icons/" + name + ".png"));
            } catch (Exception e) {
                return null;
            }
            icons.put(name, b);
        }
        return b;
    }

    public void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    public boolean start(Intent i) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return true;
        } catch (Exception e) {
            toast("Kann nicht gestartet werden");
            return false;
        }
    }

    // ---------------------------------------------------------------- list rows

    private class RowAdapter extends BaseAdapter {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public boolean isEnabled(int i) { return items.get(i).selectable(); }

        @Override
        public View getView(int pos, View v, ViewGroup parent) {
            LinearLayout row;
            TextView l, r;
            BarView bar;
            if (v == null) {
                row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                l = text();
                r = text();
                r.setGravity(Gravity.RIGHT);
                bar = new BarView(MainActivity.this);
                row.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(px(130), px(16));
                bp.rightMargin = px(12);
                row.addView(bar, bp);
                row.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                row.setTag(new Object[] {l, r, bar});
            } else {
                row = (LinearLayout) v;
                Object[] tv = (Object[]) row.getTag();
                l = (TextView) tv[0];
                r = (TextView) tv[1];
                bar = (BarView) tv[2];
            }
            Item it = items.get(pos);
            boolean s = pos == sel;
            int ink = s ? Theme.bg : Theme.fg;
            l.setTypeface(Theme.font);
            r.setTypeface(Theme.font);
            l.setTextColor(ink);
            r.setTextColor(ink);
            String val = it.value == null ? "" : it.raw ? it.value : it.value.toUpperCase(Locale.GERMAN);
            if (it.onLeft != null || it.onRight != null) val = "◀ " + val + " ▶";
            r.setText(val);
            bar.setVisibility(it.bar >= 0 ? View.VISIBLE : View.GONE);
            bar.set(it.bar, s);
            if (it.header) {
                l.setText("\u2500\u2500 " + label(it) + " " + RULE);
                l.setEllipsize(null);
                l.setTextSize(Theme.smallSp());
                row.setPadding(px(14), px(10), px(14), px(2));
                row.setMinimumHeight(0);
                row.setBackgroundColor(Theme.bg);
            } else {
                l.setText(label(it));
                l.setEllipsize(TextUtils.TruncateAt.END);
                l.setTextSize(Theme.rowSp());
                r.setTextSize(Theme.rowSp() - 2);
                row.setPadding(px(14), px(4), px(14), px(4));
                row.setMinimumHeight(px(Theme.big ? 50 : 42));
                row.setBackgroundColor(s ? Theme.fg : Theme.bg);
            }
            return row;
        }
    }

    /** Level bar: outline + filled part, both in the theme colour. */
    class BarView extends View {
        private final Paint p = new Paint();
        private float v;
        private boolean inverted;

        BarView(Context c) { super(c); }

        void set(float value, boolean inv) { v = Math.max(0, Math.min(1, value)); inverted = inv; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            int ink = inverted ? Theme.bg : Theme.fg;
            float sw = Math.max(2, px(2));
            p.setColor(ink);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(sw);
            c.drawRect(sw / 2, sw / 2, w - sw / 2, h - sw / 2, p);
            p.setStyle(Paint.Style.FILL);
            c.drawRect(sw * 2, sw * 2, sw * 2 + (w - sw * 4) * v, h - sw * 2, p);
        }
    }

    // ---------------------------------------------------------------- tile grid (start page)

    /** PocketCHIP-style tiles: outlined box, icon + label, selection inverted. */
    class TileGrid extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Rect src = new Rect();
        private final RectF dst = new RectF();

        TileGrid(Context c) { super(c); }

        int cols() { return 4; }

        private float tileW() { return (getWidth() - px(14) * 2 - px(12) * (cols() - 1)) / (float) cols(); }

        private float tileH() { return Math.min(px(150), (getHeight() - px(12) * 3) / 2f); }

        private RectF rectOf(int idx) {
            int c = idx % cols(), r = idx / cols();
            float x = px(14) + c * (tileW() + px(12));
            float y = px(12) + r * (tileH() + px(12));
            return new RectF(x, y, x + tileW(), y + tileH());
        }

        @Override protected void onDraw(Canvas c) {
            c.drawColor(Theme.bg);
            float sw = Math.max(2, px(2));
            for (int i = 0; i < items.size(); i++) {
                Item it = items.get(i);
                RectF r = rectOf(i);
                boolean s = i == sel;
                int ink = s ? Theme.bg : Theme.fg;
                p.setColorFilter(null);
                if (s) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(Theme.fg);
                    c.drawRect(r, p);
                } else {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(sw);
                    p.setColor(Theme.fg);
                    c.drawRect(r.left + sw / 2, r.top + sw / 2, r.right - sw / 2, r.bottom - sw / 2, p);
                }
                Bitmap ic = it.icon != null ? icon(it.icon) : null;
                float iconSize = r.height() * 0.44f;
                if (ic != null) {
                    src.set(0, 0, ic.getWidth(), ic.getHeight());
                    dst.set(r.centerX() - iconSize / 2, r.top + r.height() * 0.10f,
                        r.centerX() + iconSize / 2, r.top + r.height() * 0.10f + iconSize);
                    p.setStyle(Paint.Style.FILL);
                    p.setColorFilter(new PorterDuffColorFilter(ink, PorterDuff.Mode.SRC_IN));
                    c.drawBitmap(ic, src, dst, p);
                    p.setColorFilter(null);
                }
                p.setStyle(Paint.Style.FILL);
                p.setColor(ink);
                p.setTypeface(Theme.font);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize(sp(Theme.big ? 19 : 17));
                String lbl = fit(label(it), r.width() - px(10));
                c.drawText(lbl, r.centerX(), r.top + r.height() * 0.73f, p);
                if (it.value != null) {
                    p.setTextSize(sp(Theme.big ? 16 : 14));
                    c.drawText(fit(it.value.toUpperCase(Locale.GERMAN), r.width() - px(10)), r.centerX(),
                        r.top + r.height() * 0.90f, p);
                }
            }
        }

        private String fit(String s, float w) {
            if (p.measureText(s) <= w) return s;
            while (s.length() > 1 && p.measureText(s + "…") > w) s = s.substring(0, s.length() - 1);
            return s + "…";
        }

        private float sp(float v) { return v * getResources().getDisplayMetrics().scaledDensity; }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_UP) {
                for (int i = 0; i < items.size(); i++) {
                    if (rectOf(i).contains(e.getX(), e.getY())) {
                        select(i);
                        activate();
                        break;
                    }
                }
            }
            return true;
        }
    }
}
