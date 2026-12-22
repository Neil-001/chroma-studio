package dev.chromastudio.client.ui.tabs;

import dev.chromastudio.client.ModSettings;
import dev.chromastudio.client.index.BlockIndex;
import dev.chromastudio.client.index.Entry;
import dev.chromastudio.client.index.Kind;
import dev.chromastudio.client.index.Query;
import dev.chromastudio.client.index.Query.Tri;
import dev.chromastudio.client.index.Quirk;
import dev.chromastudio.client.index.TintContext;
import dev.chromastudio.core.color.Badge;
import dev.chromastudio.core.color.Face;
import dev.chromastudio.core.color.Oklch;
import dev.chromastudio.core.color.Scale;
import dev.chromastudio.core.color.Tone;
import dev.chromastudio.core.palette.Analyzer;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class MatchFilters {
    static final double LIGHTNESS_ROOM = 0.1;
    static final double ACCENT_CHROMA = 0.1;

    public Kind kind;
    public boolean fullCube, solid, opaque, sameTexture;
    public Tri tinted = Tri.ANY, creativeOnly = Tri.ANY, lightSource = Tri.ANY;
    public boolean technical;
    public boolean blockEntityRendered;
    public final Map<String, Tri> namespaces = new TreeMap<>();
    public Tone tone;
    public double lightnessMin = 0, lightnessMax = 1, chromaMin = 0, chromaMax = TargetModel.CHROMA_MAX;
    public boolean careful = true;
    public final Set<Quirk> quirksOut = EnumSet.noneOf(Quirk.class);
    public final Set<Badge> badges = EnumSet.noneOf(Badge.class);

    private List<Boolean> seen = List.of();

    public static MatchFilters fromSettings() {
        MatchFilters f = new MatchFilters();
        f.followSettings();
        return f;
    }

    public boolean followSettings() {
        List<Boolean> now = List.of(ModSettings.filterFullCube, ModSettings.filterSolid, ModSettings.filterOpaque, ModSettings.filterSurvival,
                ModSettings.technicalBlocks, ModSettings.carefulPicks);
        if (now.equals(seen)) return false;
        if (changed(now, 0)) fullCube = now.get(0);
        if (changed(now, 1)) solid = now.get(1);
        if (changed(now, 2)) opaque = now.get(2);
        if (changed(now, 3)) creativeOnly = now.get(3) ? Tri.EXCLUDE : Tri.ANY;
        if (changed(now, 4)) technical = now.get(4);
        if (changed(now, 5)) careful = now.get(5);
        seen = now;
        return true;
    }

    private boolean changed(List<Boolean> now, int i) { return seen.isEmpty() || !now.get(i).equals(seen.get(i)); }

    public void preset(String token, Oklch around) {
        if (token == null) return;
        switch (token) {
            case Analyzer.DARKER -> {
                lightnessMin = 0;
                lightnessMax = around == null ? 0.5 : Math.min(1, around.l() + LIGHTNESS_ROOM);
            }
            case Analyzer.LIGHTER -> {
                lightnessMin = around == null ? 0.5 : Math.max(0, around.l() - LIGHTNESS_ROOM);
                lightnessMax = 1;
            }
            case Analyzer.ACCENT -> {
                chromaMin = ACCENT_CHROMA;
                chromaMax = TargetModel.CHROMA_MAX;
            }
            case Analyzer.GRAINY -> {
                badges.clear();
                badges.add(Badge.GRAINY);
            }
            default -> { }
        }
    }

    public void apply(Query q) {
        q.kinds.clear();
        if (kind != null) q.kinds.add(kind);
        q.fullCube = fullCube;
        q.solid = solid;
        q.opaque = opaque;
        q.sameTexture = sameTexture;
        q.tinted = tinted;
        q.creativeOnly = creativeOnly;
        q.lightSource = lightSource;
        q.technical = technical;
        q.blockEntityRendered = blockEntityRendered;
        q.namespaces.clear();
        q.namespacesExcluded.clear();
        namespaces.forEach((namespace, how) -> {
            if (how == Tri.ONLY) q.namespaces.add(namespace);
            else if (how == Tri.EXCLUDE) q.namespacesExcluded.add(namespace);
        });
        q.tone = tone;
        q.lightnessMin = lightnessMin;
        q.lightnessMax = lightnessMax;
        q.chromaMin = chromaMin;
        q.chromaMax = chromaMax >= TargetModel.CHROMA_MAX ? Double.POSITIVE_INFINITY : chromaMax;
        q.quirksExcluded.clear();
        q.quirksExcluded.addAll(quirksOut);
        q.badges.clear();
        q.badges.addAll(badges);
    }

    public List<Entry> candidates(BlockIndex index, Face face, Scale scale, TintContext tint) {
        Query q = new Query().scale(scale).tint(tint);
        picks(q);
        return index.passing(q, face).stream().filter(e -> e.modelDraws() || e.blockEntityRendered()).toList();
    }

    public void picks(Query q) {
        apply(q);
        if (careful) carefully(q);
    }

    private void carefully(Query q) {
        q.quirksExcluded.add(Quirk.FALLS);
        q.quirksExcluded.add(Quirk.CHANGES);
        if (kind != null && kind != Kind.FULL) return;
        q.kinds.add(lightSource == Tri.ONLY ? Kind.LIGHT : Kind.FULL);
        q.quirksExcluded.addAll(EnumSet.allOf(Quirk.class));
    }

    public List<Object> state() {
        return List.of(String.valueOf(kind), fullCube, solid, opaque, sameTexture, tinted, creativeOnly, lightSource, technical, blockEntityRendered,
                Map.copyOf(namespaces), String.valueOf(tone), lightnessMin, lightnessMax, chromaMin, chromaMax, Set.copyOf(badges), careful, Set.copyOf(quirksOut));
    }

    public int extras() {
        int n = 0;
        if (sameTexture) n++;
        if (tinted != Tri.ANY) n++;
        if (creativeOnly != Tri.ANY) n++;
        if (lightSource != Tri.ANY) n++;
        if (technical != ModSettings.technicalBlocks) n++;
        if (blockEntityRendered) n++;
        if (tone != null) n++;
        if (lightnessMin > 0 || lightnessMax < 1) n++;
        if (chromaMin > 0 || chromaMax < TargetModel.CHROMA_MAX) n++;
        if (!badges.isEmpty()) n++;
        if (!quirksOut.isEmpty()) n++;
        if (careful != ModSettings.carefulPicks) n++;
        n += (int) namespaces.values().stream().filter(t -> t != Tri.ANY).count();
        return n;
    }

    public int besidesKind() { return extras() + (fullCube ? 1 : 0) + (solid ? 1 : 0) + (opaque ? 1 : 0); }
}
