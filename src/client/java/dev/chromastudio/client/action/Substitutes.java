package dev.chromastudio.client.action;

import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import dev.chromastudio.client.index.Entry;
import dev.chromastudio.client.index.Kind;
import dev.chromastudio.client.index.TintContext;
import dev.chromastudio.core.color.Color;
import dev.chromastudio.core.color.Face;
import dev.chromastudio.core.color.Scale;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.SharedConstants;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import org.jetbrains.annotations.Nullable;

public final class Substitutes {
    private static final double NAME_WEIGHT = 0.06, SAME_NAME = 0.5, SOME_NAME = 0.25, FULL_FIRST = 0.05, QUIRKY = 0.02;
    private static final int FLATTENED = 1519;
    private static final Pattern WORDS = Pattern.compile("[^a-z0-9]+");

    private record Shape(String suffix, Kind kind) {}

    private static final List<Shape> SHAPES = List.of(
            new Shape("_stairs", Kind.STAIRS),
            new Shape("_slab", Kind.SLAB),
            new Shape("_fence_gate", Kind.FENCE_GATE),
            new Shape("_fence", Kind.FENCE),
            new Shape("_trapdoor", Kind.TRAPDOOR),
            new Shape("_door", Kind.DOOR),
            new Shape("_wall", Kind.WALL),
            new Shape("_pane", Kind.PANE),
            new Shape("_glass", Kind.GLASS),
            new Shape("_carpet", Kind.CARPET),
            new Shape("_leaves", Kind.LEAVES));

    private final Map<String, Entry> byId = new HashMap<>();
    private final List<Entry> pool = new ArrayList<>();
    private final Map<Entry, Set<String>> words = new HashMap<>();
    private final Map<String, Double> rarity = new HashMap<>();

    public Substitutes(List<Entry> entries) {
        for (Entry e : entries) {
            if (e.isDefaultState()) byId.putIfAbsent(e.id(), e);
            if (!e.isDefaultState() || e.technical() || e.creativeOnly() || words.putIfAbsent(e, words(e.id())) != null)
                continue;
            pool.add(e);
            for (String word : words.get(e)) rarity.merge(word, 1.0, Double::sum);
        }
        rarity.replaceAll((word, n) -> Math.log(1 + pool.size() / n));
    }

    private static Set<String> words(String id) {
        String path = id.substring(id.indexOf(':') + 1);
        for (Shape shape : SHAPES)
            if (path.endsWith(shape.suffix)) path = path.substring(0, path.length() - shape.suffix.length());
        Set<String> out = new HashSet<>();
        for (String word : WORDS.split(path))
            if (!word.isEmpty())
                out.add(word.length() > 3 && word.endsWith("s") ? word.substring(0, word.length() - 1) : word);
        return out;
    }

    private double shared(Set<String> a, Set<String> b) {
        double common = 0, all = 0, unseen = Math.log(1 + pool.size());
        Set<String> both = new HashSet<>(a);
        both.addAll(b);
        for (String word : both) {
            double worth = rarity.getOrDefault(word, unseen);
            all += worth;
            if (a.contains(word) && b.contains(word)) common += worth;
        }
        return all == 0 ? 0 : common / all;
    }

    public List<Entry> closest(String missing, @Nullable Color colour, Set<String> taken, int limit) {
        Kind shape = null;
        for (Shape s : SHAPES) if (shape == null && missing.endsWith(s.suffix)) shape = s.kind;
        Set<String> name = words(missing);
        Entry renamed = byId.get(renamed(missing));
        record Ranked(Entry entry, double score) {}
        List<Ranked> ranked = new ArrayList<>();
        if (renamed != null && !taken.contains(renamed.id())) ranked.add(new Ranked(renamed, -1));
        for (Entry e : pool) {
            if (e == renamed || taken.contains(e.id()) || shape != null && e.kind() != shape) continue;
            double same = shared(name, words.get(e));
            if (shape == null && e.kind() != Kind.FULL && same < SAME_NAME) continue;
            if (!e.quirks().isEmpty() && shape == null && same < SAME_NAME) continue;
            double score;
            if (colour != null) score = colour.oklab().distance(plain(e).oklab()) + NAME_WEIGHT * (1 - same);
            else if (same >= SOME_NAME) score = 1 - same + (e.kind() == Kind.FULL ? 0 : FULL_FIRST);
            else continue;
            ranked.add(new Ranked(e, score + (e.quirks().isEmpty() ? 0 : QUIRKY)));
        }
        ranked.sort(Comparator.comparingDouble(Ranked::score)
                .thenComparingInt(r -> r.entry.id().length())
                .thenComparing(r -> r.entry.id()));
        return ranked.stream().limit(limit).map(Ranked::entry).toList();
    }

    private static String renamed(String id) {
        int now = SharedConstants.getCurrentVersion().getDataVersion().getVersion();
        return DataFixers.getDataFixer()
                .update(References.BLOCK_NAME, new Dynamic<>(JsonOps.INSTANCE, new JsonPrimitive(id)), FLATTENED, now)
                .asString(id);
    }

    private static Color plain(Entry e) {
        return e.face(Face.NORTH, TintContext.none()).mean(Scale.T1);
    }
}
