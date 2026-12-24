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
import dev.chromastudio.core.color.TargetModel;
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
    public final Set<Quirk> quirksOut = EnumSet.noneOf(Quirk.class);
    public final Set<Badge> badges = EnumSet.noneOf(Badge.class);

    private List<Object> seen = List.of();

    public static MatchFilters fromSettings() {
        MatchFilters f = new MatchFilters();
        f.followSettings();
        return f;
    }

    public boolean followSettings() {
        List<Object> now = List.of(
                ModSettings.filterFullCube,
                ModSettings.filterSolid,
                ModSettings.filterOpaque,
                ModSettings.filterSurvival,
                ModSettings.technicalBlocks,
                ModSettings.filterKind,
                usuallyOut());
        if (now.equals(seen)) return false;
        if (changed(now, 0)) fullCube = ModSettings.filterFullCube;
        if (changed(now, 1)) solid = ModSettings.filterSolid;
        if (changed(now, 2)) opaque = ModSettings.filterOpaque;
        if (changed(now, 3)) creativeOnly = ModSettings.filterSurvival ? Tri.EXCLUDE : Tri.ANY;
        if (changed(now, 4)) technical = ModSettings.technicalBlocks;
        if (changed(now, 5))
            kind = ModSettings.filterKind.equals(ModSettings.ALL_KINDS) ? null : Kind.valueOf(ModSettings.filterKind);
        if (changed(now, 6)) {
            quirksOut.clear();
            quirksOut.addAll(usuallyOut());
        }
        seen = now;
        return true;
    }

    private boolean changed(List<Object> now, int i) {
        return seen.isEmpty() || !now.get(i).equals(seen.get(i));
    }

    private static Set<Quirk> usuallyOut() {
        Set<Quirk> out = EnumSet.noneOf(Quirk.class);
        if (ModSettings.leaveFalls) out.add(Quirk.FALLS);
        if (ModSettings.leaveChanges) out.add(Quirk.CHANGES);
        if (ModSettings.leaveReacts) out.add(Quirk.REACTS);
        if (ModSettings.leaveGaps) out.add(Quirk.GAPS);
        if (ModSettings.leaveMixed) out.add(Quirk.MIXED);
        return out;
    }

    public boolean mayGiveLight() {
        return kind != Kind.FULL;
    }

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
            default -> {}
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
        q.lightSource = mayGiveLight() ? lightSource : Tri.ANY;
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
        apply(q);
        return drawn(index, q, face);
    }

    public List<Entry> shapedLike(Entry held, BlockIndex index, Face face, Scale scale, TintContext tint) {
        Query q = new Query().scale(scale).tint(tint);
        apply(q);
        q.kinds.clear();
        q.kinds.add(held.kind());
        q.fullCube &= held.fullCube();
        q.statesSeparately = false;
        return drawn(index, q, face);
    }

    private static List<Entry> drawn(BlockIndex index, Query q, Face face) {
        return index.passing(q, face).stream()
                .filter(e -> e.modelDraws() || e.blockEntityRendered())
                .toList();
    }

    public List<Object> state() {
        return List.of(
                String.valueOf(kind),
                fullCube,
                solid,
                opaque,
                sameTexture,
                tinted,
                creativeOnly,
                lightSource,
                technical,
                blockEntityRendered,
                Map.copyOf(namespaces),
                String.valueOf(tone),
                lightnessMin,
                lightnessMax,
                chromaMin,
                chromaMax,
                Set.copyOf(badges),
                Set.copyOf(quirksOut));
    }

    public int extras() {
        int n = 0;
        if (sameTexture) n++;
        if (tinted != Tri.ANY) n++;
        if (creativeOnly != Tri.ANY) n++;
        if (lightSource != Tri.ANY && mayGiveLight()) n++;
        if (technical != ModSettings.technicalBlocks) n++;
        if (blockEntityRendered) n++;
        if (tone != null) n++;
        if (lightnessMin > 0 || lightnessMax < 1) n++;
        if (chromaMin > 0 || chromaMax < TargetModel.CHROMA_MAX) n++;
        if (!badges.isEmpty()) n++;
        if (!quirksOut.equals(usuallyOut())) n++;
        n += (int) namespaces.values().stream().filter(t -> t != Tri.ANY).count();
        return n;
    }

    public int besidesKind() {
        return extras() + (fullCube ? 1 : 0) + (solid ? 1 : 0) + (opaque ? 1 : 0);
    }
}
