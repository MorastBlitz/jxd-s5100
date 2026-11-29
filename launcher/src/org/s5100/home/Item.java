package org.s5100.home;

/** One row in a menu page. */
public class Item {
    public interface Action { void run(); }

    public String label;
    public String value;      // right-aligned text, may be null
    public boolean header;    // section caption, not selectable
    public Action onClick;
    public Action onLeft;
    public Action onRight;
    public Action onX;        // secondary action (e.g. "forget network")
    public Object tag;
    public String icon;      // asset name for grid tiles
    public boolean raw;      // keep the label as written (games, apps, SSIDs)
    public float bar = -1;   // 0..1 draws a level bar before the value

    public Item bar(float v) { bar = v; return this; }

    public Item icon(String i) { icon = i; return this; }

    public Item raw() { raw = true; return this; }

    public static Item header(String label) {
        Item i = new Item();
        i.label = label;
        i.header = true;
        return i;
    }

    public static Item of(String label, String value, Action onClick) {
        Item i = new Item();
        i.label = label;
        i.value = value;
        i.onClick = onClick;
        return i;
    }

    public static Item info(String label, String value) {
        return of(label, value, null);
    }

    public Item adjust(Action left, Action right) {
        onLeft = left;
        onRight = right;
        return this;
    }

    public Item x(Action a) {
        onX = a;
        return this;
    }

    public boolean selectable() {
        return !header;
    }
}
