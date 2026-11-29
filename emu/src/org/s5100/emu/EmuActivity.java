package org.s5100.emu;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Plays one ROM. Started by S5100 Home with ACTION_VIEW file://rom (optional extra "core").
 * Back/Menu or Select+Start opens the pause menu (save/load state, picture, reset, quit).
 */
public class EmuActivity extends Activity {
    static final int FG = Color.rgb(0x33, 0xff, 0x33);
    static final String ROMS = "/mnt/sdcard/ROMS";
    static final String[] SCALES = {"Seitenverhältnis", "Ganzzahlig", "Vollbild"};

    private GLSurfaceView gl;
    private LinearLayout menu;
    private TextView fpsView;
    private final Handler handler = new Handler();
    private Typeface font;
    private SharedPreferences prefs;

    private String saveBase;        // /mnt/sdcard/ROMS/saves/<rom name without extension>
    private boolean loaded, menuOpen, quitting;
    private int buttons, menuSel, slot = 1;
    private long confirmUntil;
    private CoreOptions copts;
    private boolean inOptions, optForGame = true;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        prefs = getSharedPreferences("emu", MODE_PRIVATE);
        try { font = Typeface.createFromAsset(getAssets(), "fonts/DejaVuSansMono-Bold.ttf"); }
        catch (Exception e) { font = Typeface.MONOSPACE; }

        String err = open();
        if (err != null) {
            Toast.makeText(this, err, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        gl = new GLSurfaceView(this);
        gl.setEGLContextClientVersion(2);
        gl.setEGLConfigChooser(5, 6, 5, 0, 0, 0);
        gl.setRenderer(new GLSurfaceView.Renderer() {
            @Override public void onSurfaceCreated(GL10 g, EGLConfig c) { Native.glInit(); }
            @Override public void onSurfaceChanged(GL10 g, int w, int h) { Native.glResize(w, h); }
            @Override public void onDrawFrame(GL10 g) { Native.glDraw(); }
        });
        root.addView(gl);
        gl.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, android.view.MotionEvent e) {
                if (menuOpen) return true;
                int a = e.getActionMasked();
                boolean up = a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL;
                Native.touch(up ? 1 : 0, e.getX(), e.getY());
                return true;
            }
        });

        fpsView = label(14);
        fpsView.setPadding(8, 4, 8, 4);
        fpsView.setBackgroundColor(Color.BLACK);
        FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT);
        root.addView(fpsView, fp);
        fpsView.setVisibility(prefs.getBoolean("fps", false) ? View.VISIBLE : View.GONE);

        menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setBackgroundColor(Color.BLACK);
        menu.setPadding(24, 16, 24, 16);
        FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(780, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        root.addView(menu, mp);
        menu.setVisibility(View.GONE);
        setContentView(root);

        applyScale();
        applyBezel();
        Native.start();
        handler.post(fpsTick);
    }

    /** Resolve ROM + core, extract zips, load the core. Returns an error text or null. */
    private String open() {
        Uri data = getIntent().getData();
        String path = data != null ? data.getPath() : getIntent().getStringExtra("rom");
        String forced = getIntent().getStringExtra("core");
        if (path == null && forced != null) return openNoGame(forced);
        if (path == null) return "Kein Spiel angegeben";
        File rom = new File(path);
        if (!rom.isFile()) return "Datei nicht gefunden: " + rom.getName();
        String romName = rom.getName();
        if (romName.toLowerCase(Locale.US).endsWith(".zip")) {
            rom = unzip(rom);
            if (rom == null) return "ZIP enthält kein bekanntes Spiel";
        }
        String core = getIntent().getStringExtra("core");
        if (core == null) core = Cores.forExtension(rom.getName());
        romExt = rom.getName().toLowerCase(Locale.US).replaceAll(".*\\.", "");
        if (core == null) return "Unbekanntes Format: " + rom.getName();

        File saves = new File(ROMS, "saves");
        File bios = new File(ROMS, "bios");
        saves.mkdirs();
        bios.mkdirs();
        int dot = romName.lastIndexOf('.');
        saveBase = new File(saves, dot > 0 ? romName.substring(0, dot) : romName).getAbsolutePath();

        coreName = core;
        copts = new CoreOptions(prefs, core, new File(saveBase).getName());
        copts.presetAll();
        String lib = getApplicationInfo().nativeLibraryDir + "/lib" + core + ".so";
        String err = Native.load(lib, rom.getAbsolutePath(), bios.getAbsolutePath(), saves.getAbsolutePath());
        if (err != null) return err;
        loaded = true;
        copts.refresh();
        Native.loadSram(saveBase + ".srm");
        boolean skipResume = prefs.getBoolean("skip_resume_once", false);
        if (skipResume) prefs.edit().remove("skip_resume_once").commit();
        if (!skipResume && prefs.getBoolean("resume", true) && new File(saveBase + ".auto").exists()) {
            Native.loadState(saveBase + ".auto");
        }
        return null;
    }

    /** Start a core without content (ScummVM shows its own game launcher). */
    private String openNoGame(String core) {
        File saves = new File(ROMS, "saves");
        File bios = new File(ROMS, "bios");
        saves.mkdirs();
        bios.mkdirs();
        saveBase = new File(saves, core).getAbsolutePath();
        coreName = core;
        copts = new CoreOptions(prefs, core, core);
        copts.presetAll();
        String lib = getApplicationInfo().nativeLibraryDir + "/lib" + core + ".so";
        String err = Native.load(lib, "", bios.getAbsolutePath(), saves.getAbsolutePath());
        if (err != null) return err;
        loaded = true;
        copts.refresh();
        return null;
    }

    private File unzip(File zip) {
        File dir = new File(getCacheDir(), "rom");
        File[] old = dir.listFiles();
        if (old != null) for (File f : old) f.delete();
        dir.mkdirs();
        try {
            ZipInputStream in = new ZipInputStream(new java.io.FileInputStream(zip));
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                String n = new File(e.getName()).getName();
                if (e.isDirectory() || Cores.forExtension(n) == null) continue;
                File out = new File(dir, n);
                copy(in, out);
                in.close();
                return out;
            }
            in.close();
        } catch (Exception ex) {
            return null;
        }
        return null;
    }

    private static void copy(InputStream in, File out) throws Exception {
        FileOutputStream o = new FileOutputStream(out);
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        o.close();
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onPause() {
        super.onPause();
        if (!loaded) return;
        if (gl != null) gl.onPause();
        Native.setPaused(true);
        persist();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!loaded) return;
        if (gl != null) gl.onResume();
        if (!menuOpen) Native.setPaused(false);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(fpsTick);
        if (loaded) {
            Native.setPaused(true);
            persist();
            Native.shutdown();
        }
        // cores keep static state: start every game in a fresh process
        android.os.Process.killProcess(android.os.Process.myPid());
    }

    /** Battery-backed save + resume point. Emulation must be paused. */
    private void persist() {
        Native.saveSram(saveBase + ".srm");
        if (prefs.getBoolean("resume", true) && !quitting) Native.saveState(saveBase + ".auto");
    }

    private final Runnable fpsTick = new Runnable() {
        @Override public void run() {
            if (loaded && Native.shutdownRequested()) {   // core quit by itself (ScummVM "Quit")
                quitting = true;
                finish();
                return;
            }
            if (fpsView != null && fpsView.getVisibility() == View.VISIBLE)
                fpsView.setText(String.format(Locale.US, "%.1f FPS", Native.fps()));
            handler.postDelayed(this, 500);
        }
    };

    // ------------------------------------------------------------------ input

    private static int map(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP: return Native.UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return Native.DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT: return Native.LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return Native.RIGHT;
            case KeyEvent.KEYCODE_BUTTON_A: return Native.A;
            case KeyEvent.KEYCODE_BUTTON_B: return Native.B;
            case KeyEvent.KEYCODE_BUTTON_X: return Native.X;
            case KeyEvent.KEYCODE_BUTTON_Y: return Native.Y;
            case KeyEvent.KEYCODE_BUTTON_L1: return Native.L;
            case KeyEvent.KEYCODE_BUTTON_R1: return Native.R;
            case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_BUTTON_START: return Native.START;
            case KeyEvent.KEYCODE_SPACE: case KeyEvent.KEYCODE_BUTTON_SELECT: return Native.SELECT;
            default: return -1;
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN) return super.dispatchKeyEvent(e);
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (menuOpen) {
            if (down) menuKey(k);
            return true;
        }
        if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_MENU) {
            if (down && e.getRepeatCount() == 0) openMenu();
            return true;
        }
        int id = map(k);
        if (id < 0) return super.dispatchKeyEvent(e);
        if (down) buttons |= 1 << id; else buttons &= ~(1 << id);
        Native.setButtons(buttons);
        // Select + Start also opens the menu
        int combo = (1 << Native.SELECT) | (1 << Native.START);
        if (down && (buttons & combo) == combo) {
            buttons = 0;
            Native.setButtons(0);
            openMenu();
        }
        return true;
    }

    // ------------------------------------------------------------------ pause menu

    private TextView label(float sp) {
        TextView t = new TextView(this);
        t.setTypeface(font);
        t.setTextColor(FG);
        t.setTextSize(sp);
        t.setSingleLine(true);
        return t;
    }

    private void openMenu() {
        menuOpen = true;
        inOptions = false;
        buttons = 0;
        Native.setButtons(0);
        Native.setPaused(true);
        menuSel = 0;
        confirmUntil = 0;
        buildMenu();
        menu.setVisibility(View.VISIBLE);
    }

    private void closeMenu() {
        menuOpen = false;
        menu.setVisibility(View.GONE);
        Native.setPaused(false);
    }

    // main menu rows
    static final int M_RESUME = 0, M_SAVE = 1, M_LOAD = 2, M_OPTIONS = 3, M_SCALE = 4, M_FILTER = 5,
        M_BEZEL = 6, M_GRID = 7, M_FPS = 8, M_AUTORESUME = 9, M_RESET = 10, M_QUIT = 11, M_COUNT = 12;

    private String mainRow(int i) {
        boolean confirm = System.currentTimeMillis() < confirmUntil;
        switch (i) {
            case M_RESUME: return "WEITER";
            case M_SAVE: return "SPEICHERN       \u25C0 PLATZ " + slot + " \u25B6";
            case M_LOAD: return "LADEN           \u25C0 PLATZ " + slot + " \u25B6"
                + (new File(saveBase + ".st" + slot).exists() ? "" : " (LEER)");
            case M_OPTIONS: return "OPTIONEN (FARBE, HARDWARE ...)";
            case M_SCALE: return "BILD   \u25C0 " + SCALES[scaleMode()].toUpperCase(Locale.GERMAN) + " \u25B6";
            case M_FILTER: return "FILTER \u25C0 " + (prefs.getBoolean("linear", false) ? "WEICH" : "SCHARF") + " \u25B6";
            case M_BEZEL: return bezelName() == null ? "RAHMEN (NICHT FÜR DIESES SYSTEM)"
                : "RAHMEN \u25C0 " + (bezelOn() ? "AN" : "AUS") + " \u25B6";
            case M_GRID: return !handheld() ? "LCD-RASTER (NUR HANDHELDS)"
                : "LCD-RASTER \u25C0 " + (gridOn() ? "AN" : "AUS") + " \u25B6";
            case M_FPS: return "FPS    \u25C0 " + (prefs.getBoolean("fps", false) ? "AN" : "AUS") + " \u25B6";
            case M_AUTORESUME: return "FORTSETZEN BEIM START \u25C0 " + (prefs.getBoolean("resume", true) ? "AN" : "AUS") + " \u25B6";
            case M_RESET: return confirm ? "NEU STARTEN? NOCHMAL A" : "NEU STARTEN";
            default: return "BEENDEN";
        }
    }

    // options page: row 0 = scope, rows 1..n = options, last = reload
    private int optRows() { return copts.list.size() + 2; }

    private String optRow(int i) {
        if (i == 0) return "GILT FÜR   \u25C0 " + (optForGame ? "DIESES SPIEL" : "ALLE SPIELE") + " \u25B6";
        if (i == optRows() - 1) return "SPIEL NEU LADEN (FÜR HARDWARE)";
        CoreOptions.Opt o = copts.list.get(i - 1);
        String d = o.desc.toUpperCase(Locale.GERMAN);
        if (d.length() > 22) d = d.substring(0, 21) + "\u2026";
        String v = o.label();
        if (v.length() > 26) v = v.substring(0, 25) + "\u2026";
        return String.format(Locale.GERMAN, "%-22s \u25C0 %s \u25B6", d, v);
    }

    private void buildMenu() {
        menu.removeAllViews();
        TextView title = label(20);
        title.setText(inOptions ? "OPTIONEN" : "PAUSE");
        title.setPadding(8, 0, 8, 10);
        menu.addView(title);
        int n = inOptions ? optRows() : M_COUNT;
        int window = 11;                                   // rows visible at once
        int first = Math.max(0, Math.min(menuSel - window / 2, n - window));
        int last = Math.min(n, first + window);
        if (first > 0) addRow("   \u25B2", false, 14);
        for (int i = first; i < last; i++) addRow(inOptions ? optRow(i) : mainRow(i), i == menuSel, 17);
        if (last < n) addRow("   \u25BC", false, 14);
        TextView hint = label(13);
        hint.setText(inOptions ? "\u25C0\u25B6 ÄNDERN   L/R SCHNELL   B ZURÜCK" : "A AUSWÄHLEN   \u25C0\u25B6 ÄNDERN   B WEITER");
        hint.setPadding(8, 12, 8, 0);
        menu.addView(hint);
    }

    private void addRow(String text, boolean sel, float sp) {
        TextView t = label(sp);
        t.setText(text);
        t.setPadding(8, 5, 8, 5);
        if (sel) { t.setBackgroundColor(FG); t.setTextColor(Color.BLACK); }
        menu.addView(t);
    }

    private void menuKey(int k) {
        int n = inOptions ? optRows() : M_COUNT;
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP: menuSel = (menuSel + n - 1) % n; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: menuSel = (menuSel + 1) % n; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: adjust(-1); break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: adjust(1); break;
            case KeyEvent.KEYCODE_BUTTON_L1: adjust(-10); break;
            case KeyEvent.KEYCODE_BUTTON_R1: adjust(10); break;
            case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                choose(); return;
            case KeyEvent.KEYCODE_BUTTON_B: case KeyEvent.KEYCODE_BACK: case KeyEvent.KEYCODE_MENU:
                if (inOptions) { inOptions = false; menuSel = M_OPTIONS; break; }
                closeMenu(); return;
            default: return;
        }
        buildMenu();
    }

    private void adjust(int d) {
        if (inOptions) {
            if (menuSel == 0) optForGame = !optForGame;
            else if (menuSel <= copts.list.size()) copts.step(copts.list.get(menuSel - 1), d, optForGame);
            return;
        }
        int one = d > 0 ? 1 : -1;
        switch (menuSel) {
            case M_SAVE: case M_LOAD: slot = (slot + 9 + one - 1) % 9 + 1; break;
            case M_SCALE: prefs.edit().putInt(scaleKey(), (scaleMode() + 3 + one) % 3).commit(); applyScale(); break;
            case M_FILTER: prefs.edit().putBoolean("linear", !prefs.getBoolean("linear", false)).commit(); applyScale(); break;
            case M_BEZEL:
                if (bezelName() == null) break;
                prefs.edit().putBoolean("bezel." + coreName, !bezelOn()).commit();
                applyBezel();
                break;
            case M_GRID:
                if (!handheld()) break;
                prefs.edit().putBoolean("grid." + coreName, !gridOn()).commit();
                applyScale();
                break;
            case M_FPS:
                boolean f = !prefs.getBoolean("fps", false);
                prefs.edit().putBoolean("fps", f).commit();
                fpsView.setVisibility(f ? View.VISIBLE : View.GONE);
                break;
            case M_AUTORESUME: prefs.edit().putBoolean("resume", !prefs.getBoolean("resume", true)).commit(); break;
        }
    }

    private void choose() {
        if (inOptions) {
            if (menuSel == optRows() - 1) { reload(); return; }
            adjust(1);
            buildMenu();
            return;
        }
        switch (menuSel) {
            case M_RESUME: closeMenu(); return;
            case M_SAVE:
                toast(Native.saveState(saveBase + ".st" + slot) ? "Gespeichert auf Platz " + slot : "Speichern fehlgeschlagen");
                closeMenu();
                return;
            case M_LOAD:
                if (!new File(saveBase + ".st" + slot).exists()) { toast("Platz " + slot + " ist leer"); return; }
                toast(Native.loadState(saveBase + ".st" + slot) ? "Platz " + slot + " geladen" : "Laden fehlgeschlagen");
                closeMenu();
                return;
            case M_OPTIONS:
                copts.refresh();
                if (copts.list.isEmpty()) { toast("Dieser Emulator hat keine Optionen"); return; }
                inOptions = true;
                menuSel = 1;
                buildMenu();
                return;
            case M_RESET:
                if (System.currentTimeMillis() < confirmUntil) {
                    Native.reset();
                    new File(saveBase + ".auto").delete();
                    closeMenu();
                    return;
                }
                confirmUntil = System.currentTimeMillis() + 3000;
                buildMenu();
                return;
            case M_QUIT:
                Native.saveSram(saveBase + ".srm");
                if (prefs.getBoolean("resume", true)) Native.saveState(saveBase + ".auto");
                quitting = true;
                finish();
                return;
            default:
                adjust(1);
                buildMenu();
        }
    }

    /** Restart the game with the stored options (needed for hardware mode). Keeps the battery save. */
    private void reload() {
        Native.saveSram(saveBase + ".srm");
        prefs.edit().putBoolean("skip_resume_once", true).commit();
        quitting = true;
        // this process is killed in onDestroy: let the alarm service start the game again shortly after
        android.app.PendingIntent pi = android.app.PendingIntent.getActivity(this, 1, getIntent(),
            android.app.PendingIntent.FLAG_CANCEL_CURRENT | android.app.PendingIntent.FLAG_ONE_SHOT);
        ((android.app.AlarmManager) getSystemService(ALARM_SERVICE)).set(android.app.AlarmManager.RTC,
            System.currentTimeMillis() + 700, pi);
        toast("Lade neu ...");
        finish();
    }

    /** Picture mode per core; ScummVM fills the screen by default (4:3 games on a 5:3 panel). */
    private String coreName = "";
    private String romExt = "";

    /** Bezel picture for this game (assets/bezels), null if the system has none. */
    private String bezelName() {
        if ("gambatte".equals(coreName)) return "gbc".equals(romExt) ? "gbc" : "gb";
        if ("gpsp".equals(coreName)) return "gba";
        if ("picodrive".equals(coreName)) return "gg".equals(romExt) ? "gg" : "tv";
        if ("fceumm".equals(coreName) || "snes9x2005".equals(coreName)) return "tv";
        return null;
    }

    private boolean handheld() {
        String b = bezelName();
        return b != null && !b.equals("tv");
    }

    private boolean bezelOn() { return bezelName() != null && prefs.getBoolean("bezel." + coreName, true); }

    private boolean gridOn() { return handheld() && prefs.getBoolean("grid." + coreName, true); }

    private void applyBezel() {
        String n = bezelName();
        if (n == null || !bezelOn()) { Native.setBezel(null, 0, 0, 0, 0, 1, 1); return; }
        try {
            float[] win = null;
            java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(getAssets().open("bezels/bezels.txt")));
            String l;
            while ((l = r.readLine()) != null) {
                String[] p = l.trim().split(" ");
                if (p.length == 5 && p[0].equals(n))
                    win = new float[] {Float.parseFloat(p[1]), Float.parseFloat(p[2]), Float.parseFloat(p[3]), Float.parseFloat(p[4])};
            }
            r.close();
            android.graphics.Bitmap bm = android.graphics.BitmapFactory.decodeStream(getAssets().open("bezels/" + n + ".png"));
            int w = bm.getWidth(), h = bm.getHeight();
            int[] px = new int[w * h];
            bm.getPixels(px, 0, w, 0, 0, w, h);
            bm.recycle();
            if (win == null) win = new float[] {0, 0, w, h};
            Native.setBezel(px, w, h, win[0] / w, win[1] / h, win[2] / w, win[3] / h);
        } catch (Exception e) {
            Native.setBezel(null, 0, 0, 0, 0, 1, 1);
        }
    }

    private String scaleKey() { return "scale." + coreName; }

    private int scaleMode() { return prefs.getInt(scaleKey(), "scummvm".equals(coreName) ? 2 : prefs.getInt("scale", 0)); }

    private void applyScale() {
        Native.setScale(scaleMode(), prefs.getBoolean("linear", false));
        Native.setGrid(gridOn() ? 0.35f : 0f);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
