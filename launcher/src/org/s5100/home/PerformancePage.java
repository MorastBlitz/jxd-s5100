package org.s5100.home;

import java.util.List;

public class PerformancePage extends Page {
    @Override public String title() { return "Leistung"; }

    @Override public String hint() { return "◀▶ Ändern   B Zurück"; }

    @Override public int refreshMs() { return 1000; }

    @Override
    public void build(List<Item> out) {
        final int p = Perf.profile(act);
        out.add(Item.of("Profil", Perf.NAMES[p], null).adjust(
            new Item.Action() { @Override public void run() { Perf.setProfile(act, (p + 2) % 3); } },
            new Item.Action() { @Override public void run() { Perf.setProfile(act, (p + 1) % 3); } }));
        final boolean boost = Perf.gameBoost(act);
        out.add(Item.of("Beim Spielen Maximal", boost ? "Ja" : "Nein", new Item.Action() {
            @Override public void run() { Perf.setGameBoost(act, !boost); }
        }).adjust(
            new Item.Action() { @Override public void run() { Perf.setGameBoost(act, !boost); } },
            new Item.Action() { @Override public void run() { Perf.setGameBoost(act, !boost); } }));

        out.add(Item.header("Profile"));
        out.add(Item.info("Sparsam", "350-600 MHz"));
        out.add(Item.info("Ausgewogen", "350-1000 MHz nach Bedarf"));
        out.add(Item.info("Maximal", "immer 1000 MHz"));

        out.add(Item.header("Aktuell"));
        out.add(Item.info("CPU-Takt", Sys.mhz(Sys.readLong(Sys.CPU + "scaling_cur_freq", 0))));
        out.add(Item.info("Bereich", Sys.mhz(Sys.readLong(Sys.CPU + "scaling_min_freq", 0)) + " - "
            + Sys.mhz(Sys.readLong(Sys.CPU + "scaling_max_freq", 0))));
        out.add(Item.info("Governor", Sys.read(Sys.CPU + "scaling_governor")));
        long free = Sys.meminfoKb("MemFree") + Sys.meminfoKb("Cached");
        out.add(Item.info("RAM verfügbar", (free / 1024) + " MB"));
    }
}
