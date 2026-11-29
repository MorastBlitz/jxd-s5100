package org.s5100.home;

import java.io.File;
import java.util.List;

/** Game list of one console. */
public class SystemPage extends Page {
    private final GameSystem sys;
    private List<File> games;

    SystemPage(GameSystem s) { sys = s; }

    @Override public String title() { return sys.name; }

    @Override public void onShow() { games = sys.games(); }

    @Override
    public void build(List<Item> out) {
        if (!sys.hasEmulator()) {
            out.add(Item.header("Kein Emulator eingerichtet"));
        } else if (sys.noFile) {
            out.add(Item.of("Emulator öffnen", "ROM dort wählen", new Item.Action() {
                @Override public void run() { launch(null); }
            }));
            out.add(Item.header(games.size() + " Spiele"));
        }
        for (final File f : games) {
            out.add(Item.of(GameSystem.title(f), null, new Item.Action() {
                @Override public void run() { launch(f); }
            }).raw());
        }
    }

    private void launch(File rom) {
        if (!sys.hasEmulator()) {
            act.toast("Für " + sys.name + " ist noch kein Emulator installiert");
            return;
        }
        Perf.beforeGame(act);
        TouchMap.applyFor(act, sys.component.split("/")[0]);
        if (!act.start(sys.intentFor(rom))) Perf.restore(act);
    }
}
