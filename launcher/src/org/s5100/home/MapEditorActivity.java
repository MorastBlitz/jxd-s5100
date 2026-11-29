package org.s5100.home;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

/**
 * Full-screen editor: choose a button with the d-pad, tap the screen where the
 * virtual touch should land. Screen pixels = touch coordinates (800x480).
 */
public class MapEditorActivity extends Activity {
    private TouchMap map;
    private String pkg, label;
    private int cur = 0;
    private Editor view;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        Theme.load(this);
        pkg = getIntent().getStringExtra("pkg");
        label = getIntent().getStringExtra("label");
        map = TouchMap.load(this, pkg);
        if (!map.active()) { map.mode = 1; }
        view = new Editor(this);
        setContentView(view);
    }

    @Override protected void onResume() { super.onResume(); TouchMap.clear(); }

    private void done() {
        map.save(this, pkg);
        finish();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
        int n = map.keyCount();
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_BUTTON_R1:
                cur = (cur + 1) % n; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_BUTTON_L1:
                cur = (cur + n - 1) % n; break;
            case KeyEvent.KEYCODE_BUTTON_X:
                map.p[map.xIndex(cur)] = 0; map.p[map.xIndex(cur) + 1] = 0; break;
            case KeyEvent.KEYCODE_BUTTON_B: case KeyEvent.KEYCODE_BACK: case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_ENTER:
                done(); return true;
            default:
                return super.dispatchKeyEvent(e);
        }
        view.invalidate();
        return true;
    }

    class Editor extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] loc = new int[2];

        Editor(Context c) { super(c); }

        private float sp(float v) { return v * getResources().getDisplayMetrics().scaledDensity; }

        @Override protected void onDraw(Canvas c) {
            getLocationOnScreen(loc);
            c.drawColor(Theme.bg);
            p.setTypeface(Theme.font);
            p.setColor(Theme.fg);
            // grid every 80 px as orientation
            p.setStrokeWidth(1);
            for (int x = 80; x < getWidth(); x += 80) c.drawLine(x, 0, x, getHeight(), p);
            for (int y = 80; y < getHeight(); y += 80) c.drawLine(0, y, getWidth(), y, p);
            // header
            p.setStyle(Paint.Style.FILL);
            c.drawRect(0, 0, getWidth(), sp(30), p);
            p.setColor(Theme.bg);
            p.setTextSize(sp(17));
            p.setTextAlign(Paint.Align.LEFT);
            c.drawText(("TIPPE: " + map.keyName(cur) + "   ◀▶ TASTE   X LÖSCHEN   B FERTIG").toUpperCase(), sp(8), sp(21), p);
            // joystick ring
            if (map.mode == 2 && map.p[0] != 0) {
                p.setColor(Theme.fg);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(3);
                c.drawCircle(map.p[0] - loc[0], map.p[1] - loc[1], map.radius(), p);
            }
            // markers
            for (int i = 0; i < map.keyCount(); i++) {
                int x = map.p[map.xIndex(i)], y = map.p[map.xIndex(i) + 1];
                if (x == 0 || y == 0) continue;
                float cx = x - loc[0], cy = y - loc[1];
                boolean s = i == cur;
                p.setColor(Theme.fg);
                p.setStyle(s ? Paint.Style.FILL : Paint.Style.STROKE);
                p.setStrokeWidth(4);
                c.drawCircle(cx, cy, sp(24), p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(s ? Theme.bg : Theme.fg);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize(sp(18));
                String n = map.keyName(i);
                if (n.length() > 2) n = n.substring(0, 1);
                c.drawText(n, cx, cy + sp(7), p);
            }
            // list of keys at the bottom
            p.setTextAlign(Paint.Align.LEFT);
            p.setTextSize(sp(16));
            float x = sp(8);
            for (int i = 0; i < map.keyCount(); i++) {
                String n = map.keyName(i);
                boolean set = map.p[map.xIndex(i)] != 0;
                String t = " " + n + (set ? "" : "?") + " ";
                float w = p.measureText(t);
                if (i == cur) {
                    p.setColor(Theme.fg);
                    c.drawRect(x, getHeight() - sp(26), x + w, getHeight() - sp(4), p);
                    p.setColor(Theme.bg);
                } else p.setColor(Theme.fg);
                c.drawText(t, x, getHeight() - sp(9), p);
                x += w + sp(6);
            }
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_UP) {
                getLocationOnScreen(loc);
                int sx = Math.max(1, Math.round(e.getX() + loc[0]));
                int sy = Math.max(1, Math.round(e.getY() + loc[1]));
                map.p[map.xIndex(cur)] = sx;
                map.p[map.xIndex(cur) + 1] = sy;
                cur = (cur + 1) % map.keyCount();   // next button
                invalidate();
            }
            return true;
        }
    }
}
