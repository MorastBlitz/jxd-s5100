package org.s5100.home;

import java.io.File;
import java.util.List;

public class SearchResultsPage extends Page {
    private final String query;
    private final List<File> results;

    SearchResultsPage(String q, List<File> r) { query = q; results = r; }

    @Override public String title() { return "Suche: " + query; }

    @Override public String hint() { return "A Ordner öffnen   B Zurück"; }

    @Override
    public void build(List<Item> out) {
        out.add(Item.header(results.size() + (results.size() >= 500 ? "+ Treffer" : " Treffer")));
        for (final File f : results) {
            File parent = f.getParentFile();
            out.add(Item.of(f.getName() + (f.isDirectory() ? "/" : ""), parent != null ? parent.getName() : "", new Item.Action() {
                @Override public void run() {
                    act.push(new FilesPage(f.isDirectory() ? f : f.getParentFile()));
                }
            }).raw());
        }
    }
}
