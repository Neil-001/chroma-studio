package dev.chromastudio.client.ui.tabs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.chromastudio.client.FaceChoice;
import dev.chromastudio.client.ModSettings;
import dev.chromastudio.client.index.Kind;
import dev.chromastudio.client.index.Query;
import dev.chromastudio.client.index.Query.Tri;
import dev.chromastudio.client.index.Quirk;
import dev.chromastudio.core.color.Badge;
import dev.chromastudio.core.color.Face;
import dev.chromastudio.core.color.Oklch;
import dev.chromastudio.core.color.Tone;
import dev.chromastudio.core.palette.Analyzer;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MatchFiltersTest {
    @BeforeEach
    @AfterEach
    void defaults() {
        ModSettings.reset();
    }

    @Test
    void aFreshTabStartsFromTheSettings() {
        MatchFilters plain = MatchFilters.fromSettings();
        assertFalse(plain.fullCube || plain.solid || plain.opaque || plain.technical);
        assertEquals(Kind.FULL, plain.kind);
        assertEquals(Set.of(Quirk.FALLS, Quirk.CHANGES, Quirk.REACTS), plain.quirksOut);
        assertEquals(Tri.ANY, plain.creativeOnly);
        assertEquals(0, plain.extras());

        ModSettings.filterFullCube = true;
        ModSettings.filterSolid = true;
        ModSettings.filterOpaque = true;
        ModSettings.filterSurvival = true;
        ModSettings.technicalBlocks = true;
        MatchFilters f = MatchFilters.fromSettings();
        assertTrue(f.fullCube && f.solid && f.opaque && f.technical);
        assertEquals(Tri.EXCLUDE, f.creativeOnly, "survival blocks only means leaving the creative-only ones out");
    }

    @Test
    void aFilterFollowsItsSettingWhenThatIsChangedOrReset() {
        ModSettings.technicalBlocks = true;
        MatchFilters f = MatchFilters.fromSettings();
        assertTrue(f.technical);
        assertFalse(f.followSettings(), "nothing has changed yet");

        ModSettings.reset("index");
        assertTrue(f.followSettings());
        assertFalse(f.technical, "the reset reaches the filter");
        assertEquals(0, f.extras());

        f.solid = true;
        f.technical = true;
        ModSettings.filterFullCube = true;
        assertTrue(f.followSettings());
        assertTrue(f.fullCube && f.solid && f.technical);
        ModSettings.reset("matching");
        assertTrue(f.followSettings());
        assertFalse(f.fullCube);
        assertTrue(f.solid && f.technical);
    }

    @Test
    void theMatchStateBringsItsFiltersUpToDate() {
        MatchState.resetFilters();
        ModSettings.technicalBlocks = true;
        int before = MatchState.revision();
        MatchState.follow();
        assertTrue(MatchState.filters().technical);
        assertNotEquals(before, MatchState.revision(), "the tabs are told");
        ModSettings.reset("index");
        MatchState.follow();
        assertFalse(MatchState.filters().technical);
        assertEquals(0, MatchState.filters().extras());
    }

    @Test
    void everyFilterReachesTheQuery() {
        MatchFilters f = new MatchFilters();
        f.kind = Kind.STAIRS;
        f.fullCube = f.solid = f.opaque = f.sameTexture = f.technical = true;
        f.tinted = Tri.ONLY;
        f.creativeOnly = Tri.EXCLUDE;
        f.lightSource = Tri.ONLY;
        f.namespaces.put("minecraft", Tri.ONLY);
        f.namespaces.put("create", Tri.EXCLUDE);
        f.namespaces.put("farmersdelight", Tri.ANY);
        f.tone = Tone.WARM;
        f.lightnessMin = 0.2;
        f.lightnessMax = 0.7;
        f.chromaMin = 0.05;
        f.chromaMax = 0.2;
        f.badges.add(Badge.FLAT);

        f.blockEntityRendered = true;
        f.quirksOut.add(Quirk.FALLS);

        Query q = new Query();
        q.kinds.add(Kind.SLAB);
        q.namespaces.add("stale");
        q.badges.add(Badge.BUSY);
        f.apply(q);
        assertEquals(Set.of(Kind.STAIRS), q.kinds);
        assertTrue(q.fullCube && q.solid && q.opaque && q.sameTexture && q.technical);
        assertEquals(Tri.ONLY, q.tinted);
        assertEquals(Tri.EXCLUDE, q.creativeOnly);
        assertEquals(Tri.ONLY, q.lightSource);
        assertEquals(Set.of("minecraft"), q.namespaces);
        assertEquals(Set.of("create"), q.namespacesExcluded);
        assertEquals(Tone.WARM, q.tone);
        assertEquals(0.2, q.lightnessMin);
        assertEquals(0.7, q.lightnessMax);
        assertEquals(0.05, q.chromaMin);
        assertEquals(0.2, q.chromaMax);
        assertEquals(Set.of(Badge.FLAT), q.badges);
        assertTrue(q.blockEntityRendered);
        assertEquals(Set.of(Quirk.FALLS), q.quirksExcluded);
        assertEquals(13, f.extras(), "eleven filters behind More and two mods, each counted once");
    }

    @Test
    void anyFilterChangesTheStateAndTheOnesBesideTheKindAreCounted() {
        for (String leave : List.of("leaveFalls", "leaveChanges", "leaveReacts")) ModSettings.set(leave, false);
        MatchFilters f = new MatchFilters();
        assertEquals(new MatchFilters().state(), f.state());
        assertEquals(0, f.besidesKind());
        List<Runnable> changes = List.of(
                () -> f.kind = Kind.SLAB,
                () -> f.fullCube = true,
                () -> f.solid = true,
                () -> f.opaque = true,
                () -> f.sameTexture = true,
                () -> f.tinted = Tri.ONLY,
                () -> f.creativeOnly = Tri.EXCLUDE,
                () -> f.lightSource = Tri.EXCLUDE,
                () -> f.technical = true,
                () -> f.blockEntityRendered = true,
                () -> f.namespaces.put("create", Tri.EXCLUDE),
                () -> f.tone = Tone.COOL,
                () -> f.lightnessMin = 0.1,
                () -> f.lightnessMax = 0.9,
                () -> f.chromaMin = 0.01,
                () -> f.chromaMax = 0.3,
                () -> f.badges.add(Badge.BUSY),
                () -> f.quirksOut.add(Quirk.GAPS));
        for (int i = 0; i < changes.size(); i++) {
            List<Object> before = f.state();
            changes.get(i).run();
            assertNotEquals(before, f.state(), "change " + i);
        }
        assertEquals(
                f.extras() + 3, f.besidesKind(), "the cube, solid and opaque chips count beside those behind More");
        f.kind = null;
        assertEquals(f.extras() + 3, f.besidesKind(), "the kind doesn't count: the tab shows it");
    }

    @Test
    void theTabsShareOneSetOfFilters() {
        MatchState.resetFilters();
        MatchFilters shared = MatchState.filters();
        assertSame(shared, MatchState.filters());
        shared.kind = Kind.STAIRS;
        shared.creativeOnly = Tri.EXCLUDE;
        Query q = new Query();
        MatchState.filters().apply(q);
        assertEquals(Set.of(Kind.STAIRS), q.kinds);
        assertEquals(Tri.EXCLUDE, q.creativeOnly);
        MatchState.resetFilters();
        assertEquals(Kind.FULL, MatchState.filters().kind);
        assertEquals(0, MatchState.filters().besidesKind());
    }

    @Test
    void whatIsLeftOutFollowsItsSettingsAndCountsOnceChanged() {
        MatchFilters f = MatchFilters.fromSettings();
        f.kind = Kind.SLAB;
        ModSettings.leaveMixed = true;
        assertTrue(f.followSettings());
        assertEquals(Set.of(Quirk.FALLS, Quirk.CHANGES, Quirk.REACTS, Quirk.MIXED), f.quirksOut);
        assertEquals(Kind.SLAB, f.kind, "a kind picked by hand stays");
        assertEquals(0, f.extras());
        f.quirksOut.remove(Quirk.FALLS);
        assertEquals(1, f.extras());
        ModSettings.filterKind = ModSettings.ALL_KINDS;
        assertTrue(f.followSettings());
        assertNull(f.kind);
        assertEquals(
                Set.of(Quirk.CHANGES, Quirk.REACTS, Quirk.MIXED), f.quirksOut, "another setting leaves these alone");
    }

    @Test
    void lightOnlyMattersToKindsThatCanGlow() {
        MatchFilters f = MatchFilters.fromSettings();
        f.lightSource = Tri.ONLY;
        Query q = new Query();
        f.apply(q);
        assertEquals(Tri.ANY, q.lightSource, "a plain block never glows, so the filter would empty the list");
        assertEquals(0, f.extras());
        f.kind = null;
        f.apply(q);
        assertEquals(Tri.ONLY, q.lightSource);
    }

    @Test
    void noFiltersLeaveTheQueryOpen() {
        Query q = new Query();
        new MatchFilters().apply(q);
        assertTrue(q.kinds.isEmpty() && q.namespaces.isEmpty() && q.namespacesExcluded.isEmpty() && q.badges.isEmpty());
        assertNull(q.tone);
        assertFalse(q.blockEntityRendered, "chests and the like stay out until asked for");
        assertEquals(Double.POSITIVE_INFINITY, q.chromaMax, "the chroma slider's top is no limit at all");
        assertEquals(1, q.lightnessMax);
    }

    @Test
    void anAnalyseFixNarrowsTheFilters() {
        Oklch dark = new Oklch(0.3, 0.02, 80);
        MatchFilters darker = new MatchFilters();
        darker.preset(Analyzer.DARKER, dark);
        assertEquals(0, darker.lightnessMin);
        assertEquals(0.4, darker.lightnessMax, 1e-9);

        MatchFilters lighter = new MatchFilters();
        lighter.preset(Analyzer.LIGHTER, new Oklch(0.8, 0.02, 80));
        assertEquals(0.7, lighter.lightnessMin, 1e-9);
        assertEquals(1, lighter.lightnessMax);

        MatchFilters accent = new MatchFilters();
        accent.preset(Analyzer.ACCENT, dark);
        assertEquals(MatchFilters.ACCENT_CHROMA, accent.chromaMin);

        MatchFilters grainy = new MatchFilters();
        grainy.badges.add(Badge.BUSY);
        grainy.preset(Analyzer.GRAINY, null);
        assertEquals(Set.of(Badge.GRAINY), grainy.badges);

        MatchFilters untouched = MatchFilters.fromSettings();
        untouched.preset(Analyzer.NO_FILTER, dark);
        untouched.preset("something new", dark);
        untouched.preset(null, dark);
        assertEquals(0, untouched.extras());
    }

    @Test
    void theFaceControlBecomesTheFacesAQueryScores() {
        Query q = new Query();
        MatchState.face(q, FaceChoice.SIDE);
        assertEquals(Face.ANY, q.face);
        assertEquals(Set.of(Face.NORTH, Face.SOUTH, Face.WEST, Face.EAST), q.faces);
        MatchState.face(q, FaceChoice.ANY);
        assertEquals(Face.ANY, q.face);
        assertTrue(q.faces.isEmpty(), "any face means all six again");
        MatchState.face(q, FaceChoice.TOP);
        assertEquals(Face.UP, q.face);
        MatchState.face(q, FaceChoice.BOTTOM);
        assertEquals(Face.DOWN, q.face);
        MatchState.face(q, FaceChoice.WEST);
        assertEquals(Face.WEST, q.face);
    }
}
