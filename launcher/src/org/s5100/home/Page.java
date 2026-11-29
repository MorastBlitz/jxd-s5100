package org.s5100.home;

import android.view.KeyEvent;
import java.util.List;

/** A menu screen. Subclasses fill the item list in build(). */
public abstract class Page {
    protected MainActivity act;
    Object lastSel;   // selected row, restored when returning to this page

    void attach(MainActivity a) { act = a; }

    public abstract String title();

    /** Fill the rows. Called on show and on every refresh. */
    public abstract void build(List<Item> out);

    /** Refresh interval in ms, 0 = only on demand. */
    public int refreshMs() { return 0; }

    /** Show the items as a tile grid instead of a list. */
    public boolean grid() { return false; }

    /** Button hint line at the bottom. */
    public String hint() { return "A Auswählen   B Zurück   L/R Blättern"; }

    public void onShow() {}
    public void onHide() {}

    /** Return true to consume a key before the default navigation. */
    public boolean onKey(int keyCode, KeyEvent ev) { return false; }

    protected void refresh() { if (act != null) act.refresh(); }
}
