package dev.chromastudio.core.palette;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.chromastudio.core.color.Color;
import dev.chromastudio.core.color.Distribution;
import dev.chromastudio.core.color.Metric;
import dev.chromastudio.core.color.Oklch;
import dev.chromastudio.core.palette.Gradient.Candidate;
import dev.chromastudio.core.palette.Gradient.Result;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GradientTest {
    private static Oklch grey(double l) {
        return new Oklch(l, 0, 0);
    }

    private static Candidate flat(String key, Oklch colour, double spread) {
        return new Candidate(key, Distribution.of(Color.ofOklch(colour)), spread);
    }

    private static double distance(Oklch a, Oklch b) {
        return Metric.OKLAB.distance(Color.ofOklch(a), Color.ofOklch(b));
    }

    private static List<Candidate> randomCandidates(int count, long seed) {
        Random random = new Random(seed);
        List<Candidate> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            Color a = Color.ofRgb(random.nextInt(0x1000000)), b = Color.ofRgb(random.nextInt(0x1000000));
            double share = random.nextDouble(0.1, 0.9);
            out.add(new Candidate(
                    i, Distribution.of(List.of(a, b), List.of(share, 1 - share)), random.nextDouble(0.2)));
        }
        return out;
    }

    private static List<Object> keys(Result result) {
        return result.steps().stream().map(Candidate::key).toList();
    }

    private static double[][] costs(List<Oklch> ideal, List<Candidate> candidates, Metric metric) {
        double[][] cost = new double[ideal.size()][candidates.size()];
        for (int i = 0; i < cost.length; i++) {
            Distribution target = Distribution.of(Color.ofOklch(ideal.get(i)));
            for (int j = 0; j < cost[i].length; j++)
                cost[i][j] = target.emd(candidates.get(j).distribution(), metric);
        }
        return cost;
    }

    private static double total(double[][] cost, int[] columns) {
        double total = 0;
        for (int i = 0; i < columns.length; i++) total += cost[i][columns[i]];
        return total;
    }

    private static double bruteForce(double[][] cost, int row, boolean[] taken) {
        if (row == cost.length) return 0;
        double best = Double.POSITIVE_INFINITY;
        for (int j = 0; j < cost[row].length; j++) {
            if (taken[j]) continue;
            taken[j] = true;
            best = Math.min(best, cost[row][j] + bruteForce(cost, row + 1, taken));
            taken[j] = false;
        }
        return best;
    }

    @Test
    void theAssignmentIsTheBestOnAHandSolvedMatrix() {
        double[][] cost = {
            {1, 2, 3},
            {2, 4, 6},
            {3, 6, 9}
        };
        assertArrayEquals(new int[] {2, 1, 0}, Gradient.assign(cost));
        assertEquals(10, total(cost, Gradient.assign(cost)));
    }

    @Test
    void theAssignmentMatchesTryingEveryOne() {
        Random random = new Random(11);
        for (int round = 0; round < 200; round++) {
            int n = 1 + random.nextInt(5), m = n + random.nextInt(4);
            double[][] cost = new double[n][m];
            for (double[] row : cost) for (int j = 0; j < m; j++) row[j] = random.nextInt(20) / 4.0;
            int[] columns = Gradient.assign(cost);
            assertEquals(n, new HashSet<>(Arrays.stream(columns).boxed().toList()).size(), "a column was used twice");
            assertEquals(bruteForce(cost, 0, new boolean[m]), total(cost, columns), 1e-9, "round " + round);
        }
    }

    @Test
    void aStepGivesUpItsNearestBlockWhenThatIsBetterOverall() {
        List<Oklch> ideal = List.of(grey(0.50), grey(0.55));
        List<Candidate> candidates = List.of(flat("A", grey(0.54), 0), flat("B", grey(0.40), 0));
        Result result = Gradient.solve(ideal, candidates, Metric.OKLAB, GradientFit.CLOSEST);
        assertEquals(List.of("B", "A"), keys(result));
        assertEquals(
                (distance(grey(0.50), grey(0.40)) + distance(grey(0.55), grey(0.54))) / 2, result.meanDeltaE(), 1e-12);
        assertEquals(0.055, result.meanDeltaE(), 5e-3);
        assertEquals(ideal, result.ideal());
    }

    @Test
    void noBlockIsUsedTwiceEvenWhenEveryStepWantsTheSameOne() {
        List<Candidate> candidates = new ArrayList<>();
        for (int i = 0; i < 20; i++) candidates.add(flat("c" + i, grey(0.30 + 0.02 * i), 0));
        List<Oklch> ideal = new ArrayList<>();
        for (int i = 0; i < 8; i++) ideal.add(grey(0.50));
        Result result = Gradient.solve(ideal, candidates, Metric.OKLAB, GradientFit.CLOSEST);
        Set<Object> used = new HashSet<>(keys(result));
        assertEquals(8, used.size());
        for (int i = 7; i <= 13; i++) assertTrue(used.contains("c" + i), "c" + i);
        assertTrue(used.contains("c6") || used.contains("c14"));
    }

    @Test
    void candidatesWithTheSameKeyAreOneBlock() {
        Candidate same = flat("same", grey(0.5), 0), other = flat("other", grey(0.9), 0);
        List<Oklch> ideal = List.of(grey(0.5), grey(0.5));
        Result result = Gradient.solve(
                ideal, List.of(same, same, other, flat("same", grey(0.51), 0)), Metric.OKLAB, GradientFit.CLOSEST);
        assertEquals(2, new HashSet<>(keys(result)).size());
        assertTrue(result.steps().contains(same));
        assertTrue(result.steps().contains(other));
        assertThrows(
                IllegalArgumentException.class,
                () -> Gradient.solve(ideal, List.of(same, same), Metric.OKLAB, GradientFit.CLOSEST));
    }

    @Test
    void thePoolDoesNotChangeTheResult() {
        for (int steps : new int[] {6, 24}) {
            List<Candidate> candidates = randomCandidates(600, steps);
            List<Oklch> ideal = Ramp.of(
                    List.of(new Oklch(0.3, 0.1, 20), new Oklch(0.8, 0.12, 200)), steps, Easing.LINEAR, HueArc.SHORTEST);
            double[][] cost = costs(ideal, candidates, Metric.OKLAB);
            assertTrue(Gradient.pool(cost).length < 600, "the pool should leave candidates out");
            double best = total(cost, Gradient.assign(cost));

            Result result = Gradient.solve(ideal, candidates, Metric.OKLAB, GradientFit.CLOSEST);
            assertEquals(best / steps, result.meanDeltaE(), 1e-12, steps + " steps");
            assertEquals(steps, new HashSet<>(keys(result)).size());
        }
    }

    @Test
    void thePoolHoldsEachStepsNearest() {
        double[][] cost = new double[2][40];
        for (int j = 0; j < 40; j++) {
            cost[0][j] = j;
            cost[1][j] = 39 - j;
        }
        int[] pool = Gradient.pool(cost);
        assertEquals(2 * Gradient.NEAREST, pool.length);
        for (int k = 0; k < Gradient.NEAREST; k++) {
            assertEquals(k, pool[k]);
            assertEquals(40 - Gradient.NEAREST + k, pool[Gradient.NEAREST + k]);
        }
    }

    @Test
    void matchingSpreadPrefersTheTextureOfTheEnds() {
        List<Oklch> ideal = List.of(grey(0.3), grey(0.5), grey(0.7));
        List<Candidate> candidates = List.of(
                flat("dark", grey(0.3), 0.10),
                flat("light", grey(0.7), 0.10),
                flat("smooth", grey(0.5), 0.00),
                flat("alike", grey(0.52), 0.10));
        Result plain = Gradient.solve(ideal, candidates, Metric.OKLAB, GradientFit.CLOSEST);
        assertEquals(List.of("dark", "smooth", "light"), keys(plain));
        assertEquals(0, plain.meanDeltaE(), 1e-9);

        Result matched = Gradient.solve(ideal, candidates, Metric.OKLAB, GradientFit.TEXTURE);
        assertEquals(List.of("dark", "alike", "light"), keys(matched));
        assertEquals(distance(grey(0.5), grey(0.52)) / 3, matched.meanDeltaE(), 1e-12);
    }

    @Test
    void theSpreadTargetIsTheMeanOfTheEndsBestBlocks() {
        List<Oklch> ideal = List.of(grey(0.3), grey(0.5), grey(0.7));
        List<Candidate> candidates = List.of(
                flat("dark", grey(0.3), 0.02),
                flat("light", grey(0.7), 0.10),
                flat("low", grey(0.5), 0.02),
                flat("mid", grey(0.5), 0.06),
                flat("high", grey(0.5), 0.10));
        assertEquals(
                List.of("dark", "mid", "light"),
                keys(Gradient.solve(ideal, candidates, Metric.OKLAB, GradientFit.TEXTURE)));
    }

    @Test
    void everyMetricWorks() {
        List<Oklch> ideal =
                Ramp.of(List.of(new Oklch(0.3, 0.1, 20), new Oklch(0.8, 0.12, 200)), 5, Easing.SMOOTH, HueArc.SHORTEST);
        List<Candidate> candidates = randomCandidates(50, 3);
        for (Metric metric : Metric.values()) {
            Result result = Gradient.solve(ideal, candidates, metric, GradientFit.TEXTURE);
            assertEquals(5, new HashSet<>(keys(result)).size(), metric.toString());
            assertTrue(result.meanDeltaE() >= 0, metric.toString());
        }
    }

    @Test
    void thirtyTwoStepsFromTwoThousandCandidates() {
        List<Candidate> candidates = randomCandidates(2000, 5);
        List<Oklch> ideal = Ramp.of(
                List.of(new Oklch(0.25, 0.08, 30), new Oklch(0.6, 0.15, 150), new Oklch(0.9, 0.05, 260)),
                32,
                Easing.LINEAR,
                HueArc.SHORTEST);
        Result result = Gradient.solve(ideal, candidates, Metric.OKLAB, GradientFit.TEXTURE);
        assertEquals(32, result.steps().size());
        assertEquals(32, new HashSet<>(keys(result)).size());
    }

    @Test
    void tooFewCandidatesAreRefused() {
        List<Oklch> ideal = List.of(grey(0.3), grey(0.5), grey(0.7));
        List<Candidate> two = List.of(flat("a", grey(0.3), 0), flat("b", grey(0.5), 0));
        assertThrows(
                IllegalArgumentException.class, () -> Gradient.solve(ideal, two, Metric.OKLAB, GradientFit.CLOSEST));
        assertEquals(
                List.of(),
                Gradient.solve(List.of(), two, Metric.OKLAB, GradientFit.CLOSEST)
                        .steps());
    }

    @Test
    void aPinnedStepKeepsItsBlockThroughASolve() {
        List<Candidate> candidates = new ArrayList<>();
        for (int i = 0; i < 20; i++) candidates.add(flat("c" + i, grey(0.30 + 0.02 * i), 0));
        List<Oklch> ideal = List.of(grey(0.30), grey(0.40), grey(0.50), grey(0.60));
        assertEquals(
                List.of("c0", "c5", "c10", "c15"),
                keys(Gradient.solve(ideal, candidates, Metric.OKLAB, GradientFit.CLOSEST)));

        Result pinned = Gradient.solve(ideal, candidates, Metric.OKLAB, GradientFit.CLOSEST, Map.of(1, "c19"));
        assertEquals(List.of("c0", "c19", "c10", "c15"), keys(pinned));
        assertEquals(distance(grey(0.40), grey(0.68)) / 4, pinned.meanDeltaE(), 1e-12);

        Result both = Gradient.solve(ideal, candidates, Metric.OKLAB, GradientFit.CLOSEST, Map.of(1, "c19", 3, "c2"));
        assertEquals(List.of("c0", "c19", "c10", "c2"), keys(both));
    }

    @Test
    void aPinnedBlockIsNeverRepeatedInAnotherStep() {
        List<Candidate> candidates = new ArrayList<>();
        for (int i = 0; i < 20; i++) candidates.add(flat("c" + i, grey(0.30 + 0.02 * i), 0));
        List<Oklch> ideal = List.of(grey(0.30), grey(0.40), grey(0.50), grey(0.60));
        Result result = Gradient.solve(ideal, candidates, Metric.OKLAB, GradientFit.CLOSEST, Map.of(0, "c10"));
        assertEquals("c10", keys(result).getFirst());
        assertEquals(4, new HashSet<>(keys(result)).size());
        assertEquals("c5", keys(result).get(1));
        assertTrue(
                Set.of("c9", "c11").contains(keys(result).get(2)), keys(result).toString());

        Random random = new Random(5);
        for (int round = 0; round < 50; round++) {
            int steps = 2 + random.nextInt(5);
            List<Candidate> some = randomCandidates(steps + 1 + random.nextInt(6), round);
            List<Oklch> colours = new ArrayList<>();
            for (int i = 0; i < steps; i++) colours.add(new Oklch(0.5, 0.05, 100));
            double[][] cost = costs(colours, some, Metric.OKLAB);
            Result free = Gradient.solve(colours, some, Metric.OKLAB, GradientFit.CLOSEST);
            Object a = keys(free).getFirst(), b = keys(free).getLast();
            Result swapped =
                    Gradient.solve(colours, some, Metric.OKLAB, GradientFit.CLOSEST, Map.of(0, b, steps - 1, a));
            assertEquals(b, keys(swapped).getFirst());
            assertEquals(a, keys(swapped).getLast());
            assertEquals(steps, new HashSet<>(keys(swapped)).size(), "round " + round);
            boolean[] taken = new boolean[some.size()];
            taken[(Integer) a] = taken[(Integer) b] = true;
            double[][] rest = Arrays.copyOfRange(cost, 1, steps - 1);
            double best = cost[0][(Integer) b] + cost[steps - 1][(Integer) a] + bruteForce(rest, 0, taken);
            assertEquals(best / steps, swapped.meanDeltaE(), 1e-9, "round " + round);
        }
    }

    @Test
    void aPinThatCannotHoldIsLeftOut() {
        List<Oklch> ideal = List.of(grey(0.3), grey(0.7));
        List<Candidate> candidates =
                List.of(flat("dark", grey(0.3), 0), flat("light", grey(0.7), 0), flat("mid", grey(0.5), 0));
        assertEquals(
                List.of("dark", "light"),
                keys(Gradient.solve(
                        ideal, candidates, Metric.OKLAB, GradientFit.CLOSEST, Map.of(0, "gone", 5, "mid"))));
        assertEquals(
                List.of("mid", "light"),
                keys(Gradient.solve(ideal, candidates, Metric.OKLAB, GradientFit.CLOSEST, Map.of(0, "mid", 1, "mid"))));
        assertEquals(
                List.of("light", "dark"),
                keys(Gradient.solve(
                        ideal, candidates, Metric.OKLAB, GradientFit.CLOSEST, Map.of(0, "light", 1, "dark"))));
    }

    @Test
    void theClosestToAStepComeNearestFirstWithoutTheUsedOnes() {
        List<Candidate> candidates = new ArrayList<>();
        for (int i = 0; i < 20; i++) candidates.add(flat("c" + i, grey(0.30 + 0.02 * i), 0));
        candidates.add(flat("c10", grey(0.9), 0));
        List<Gradient.Option> options = Gradient.closest(grey(0.50), candidates, Metric.OKLAB, Set.of("c9", "c12"), 3);
        assertEquals(
                List.of("c10", "c11", "c8"),
                options.stream().map(o -> o.candidate().key()).toList());
        assertEquals(0, options.getFirst().deltaE(), 1e-12);
        assertEquals(
                distance(grey(0.50), grey(0.30 + 0.02 * 8)), options.getLast().deltaE(), 1e-12);
        assertEquals(
                18,
                Gradient.closest(grey(0.50), candidates, Metric.OKLAB, Set.of("c9", "c12"), 100)
                        .size());
    }

    private static Candidate shade(String key, double l, double c, double h) {
        return flat(key, new Oklch(l, c, h), 0);
    }

    private static double roughness(List<Oklch> ideal, Result result) {
        double worst = 0;
        for (int i = 1; i < ideal.size(); i++) {
            var from = result.steps().get(i - 1).distribution().mean().oklab();
            var to = result.steps().get(i).distribution().mean().oklab();
            worst = Math.max(
                    worst,
                    Gradient.uneven(
                            from,
                            to,
                            Color.ofOklch(ideal.get(i - 1)).oklab(),
                            Color.ofOklch(ideal.get(i)).oklab()));
        }
        return worst;
    }

    @Test
    void aSmoothGradientPassesOverABlockThatStandsOut() {
        List<Oklch> ideal = List.of(grey(0.3), grey(0.4), grey(0.5), grey(0.6), grey(0.7));
        List<Candidate> all = List.of(
                shade("a", 0.33, 0, 0),
                shade("b", 0.43, 0, 0),
                shade("c", 0.53, 0, 0),
                shade("d", 0.63, 0, 0),
                shade("e", 0.73, 0, 0),
                shade("yellow", 0.5, 0.028, 100));
        Result closest = Gradient.solve(ideal, all, Metric.OKLAB, GradientFit.CLOSEST, Map.of()),
                smooth = Gradient.solve(ideal, all, Metric.OKLAB, GradientFit.SMOOTH, Map.of());
        assertEquals(List.of("a", "b", "yellow", "d", "e"), keys(closest));
        assertEquals(List.of("a", "b", "c", "d", "e"), keys(smooth));
        assertTrue(roughness(ideal, smooth) < roughness(ideal, closest));
    }

    @Test
    void aSmoothGradientUsesEachLookOnceWhileItCan() {
        List<Oklch> ideal = List.of(grey(0.5), grey(0.52), grey(0.54));
        List<Candidate> twins = List.of(
                shade("stone", 0.5, 0, 0),
                shade("twin", 0.501, 0, 0),
                shade("andesite", 0.53, 0, 0),
                shade("tuff", 0.56, 0, 0));
        List<Object> chosen = keys(Gradient.solve(ideal, twins, Metric.OKLAB, GradientFit.SMOOTH, Map.of()));
        assertEquals(Set.of("andesite", "tuff"), new HashSet<>(chosen.subList(1, 3)));
        assertEquals(
                3,
                new HashSet<>(keys(
                                Gradient.solve(ideal, twins.subList(0, 3), Metric.OKLAB, GradientFit.SMOOTH, Map.of())))
                        .size(),
                "twins fill in when nothing else is left");
    }

    @Test
    void aSmoothGradientKeepsPinsAndEveryStepDifferent() {
        List<Oklch> ideal = new ArrayList<>();
        for (int i = 0; i < 32; i++) ideal.add(new Oklch(0.2 + i * 0.02, 0.05, 40 + i * 6));
        for (Metric metric : Metric.values()) {
            for (int count : List.of(32, 33, 60, 400)) {
                List<Candidate> all = randomCandidates(count, count);
                Result r = Gradient.solve(ideal, all, metric, GradientFit.SMOOTH, Map.of(3, 7, 31, 0));
                assertEquals(32, new HashSet<>(keys(r)).size(), metric + " from " + count);
                assertEquals(7, keys(r).get(3));
                assertEquals(0, keys(r).get(31));
                assertEquals(
                        keys(r), keys(Gradient.solve(ideal, all, metric, GradientFit.SMOOTH, Map.of(3, 7, 31, 0))));
            }
        }
    }

    private static Candidate textured(String key, double spread, Object... shades) {
        List<Color> colours = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        for (int i = 0; i < shades.length; i += 2) {
            colours.add(Color.ofRgb((int) shades[i]));
            weights.add((double) shades[i + 1]);
        }
        return new Candidate(key, Distribution.of(colours, weights), spread);
    }

    @Test
    void aSmoothGradientKeepsItsHueWhereOnlyTexturedBlocksHaveIt() {
        List<Oklch> ideal = List.of(Color.ofRgb(0x35656B).oklch());
        Candidate planks = textured(
                "warped_planks", 0.094, 0x347E7A, 0.4375, 0x23524A, 0.21875, 0x255F59, 0.1875, 0x2C6A65, 0.15625);
        Candidate grey = textured("cyan_terracotta", 0.007, 0x575B5B, 1.0);
        assertEquals(
                List.of("cyan_terracotta"),
                keys(Gradient.solve(ideal, List.of(grey, planks), Metric.OKLAB, GradientFit.CLOSEST, Map.of())));
        assertEquals(
                List.of("warped_planks"),
                keys(Gradient.solve(ideal, List.of(grey, planks), Metric.OKLAB, GradientFit.SMOOTH, Map.of())));
    }

    @Test
    void aSmoothGradientAvoidsSpeckledColours() {
        List<Oklch> ideal = List.of(grey(0.6));
        Candidate speckled = textured("speckled", 0.05, 0x908080, 0.5, 0x809090, 0.5),
                plain = flat("plain", grey(0.63), 0.05);
        assertEquals(
                List.of("plain"),
                keys(Gradient.solve(ideal, List.of(speckled, plain), Metric.OKLAB, GradientFit.SMOOTH, Map.of())));
    }
}
