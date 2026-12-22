package dev.chromastudio.core.palette;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Palette {
    public String name;
    public List<String> tags = new ArrayList<>();
    public String notes = "";
    public final List<PaletteEntry> entries = new ArrayList<>();
    public final Map<String, String> house = new LinkedHashMap<>();
    public final Map<String, Integer> colours = new LinkedHashMap<>();
    public boolean preset;

    public Palette() {
        this("");
    }

    public Palette(String name) {
        this.name = name;
    }

    public Palette copy() {
        Palette out = new Palette(name);
        out.tags.addAll(tags);
        out.notes = notes;
        out.entries.addAll(entries);
        out.house.putAll(house);
        out.colours.putAll(colours);
        return out;
    }

    public void replace(PaletteEntry old, PaletteEntry with) {
        int at = entries.indexOf(old);
        if (at < 0) return;
        for (int i = 0; i < entries.size(); i++) {
            PaletteEntry e = entries.get(i);
            if (i == at || !e.idWithProperties().equals(with.idWithProperties())) continue;
            entries.set(i, e.withWeight(e.weight() + old.weight()));
            entries.remove(at);
            return;
        }
        entries.set(at, with.withWeight(old.weight()));
    }
}
