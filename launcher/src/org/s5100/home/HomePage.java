package org.s5100.home;

import java.util.List;

/** Start page: consoles that have games, all apps, settings. */
public class HomePage extends Page {
    private List<GameSystem> systems;

    @Override public String title() { return "S5100"; }

    @Override public boolean grid() { return true; }

    @Override public String hint() { return "A Öffnen   Select Einstellungen"; }

    @Override public void onShow() { systems = GameSystem.load(); }

    private boolean emuInstalled() {
        try { act.getPackageManager().getPackageInfo("org.s5100.emu", 0); return true; }
        catch (Exception e) { return false; }
    }

    @Override
    public void build(List<Item> out) {
        int shown = 0;
        for (final GameSystem s : systems) {
            int n = s.games().size();
            if (n == 0) continue;
            shown++;
            out.add(Item.of(s.name, n + (n == 1 ? " Spiel" : " Spiele"), new Item.Action() {
                @Override public void run() { act.push(new SystemPage(s)); }
            }).icon(s.icon()));
        }
        if (emuInstalled()) {
            out.add(Item.of("ScummVM", null, new Item.Action() {
                @Override public void run() {
                    android.content.Intent i = new android.content.Intent();
                    i.setComponent(android.content.ComponentName.unflattenFromString(GameSystem.EMU));
                    i.putExtra("core", "scummvm");
                    Perf.beforeGame(act);
                    if (!act.start(i)) Perf.restore(act);
                }
            }).icon("scummvm"));
        }
        out.add(Item.of("Apps", null, new Item.Action() {
            @Override public void run() { act.push(new AppsPage()); }
        }).icon("apps"));
        out.add(Item.of("Dateien", null, new Item.Action() {
            @Override public void run() { act.push(new FilesPage(null)); }
        }).icon("folder"));
        out.add(Item.of("Upload", UploadService.isOn() ? "An" : null, new Item.Action() {
            @Override public void run() { act.push(new UploadPage()); }
        }).icon("upload"));
        out.add(Item.of("Einstellungen", null, new Item.Action() {
            @Override public void run() { act.push(new SettingsPage()); }
        }).icon("gear"));
    }
}
