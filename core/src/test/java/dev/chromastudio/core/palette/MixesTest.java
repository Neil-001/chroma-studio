package dev.chromastudio.core.palette;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.chromastudio.core.color.Color;
import dev.chromastudio.core.color.Metric;
import dev.chromastudio.core.color.Oklch;
import dev.chromastudio.core.palette.Mixes.Mix;
import dev.chromastudio.core.palette.Mixes.Part;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class MixesTest {
    private static Part part(String key, double l, double c, double h) {
        return new Part(key, Color.ofOklch(new Oklch(l, c, h)), 0.03);
    }

    private static Color grey(double l) {
        return Color.ofOklch(new Oklch(l, 0, 0));
    }

    @Test
    void twoBlocksMakeTheShadeBetweenThem() {
        List<Part> parts = List.of(part("dark", 0.5, 0, 0), part("light", 0.6, 0, 0), part("red", 0.55, 0.15, 25));
        Mix even = Mixes.find(grey(0.553), parts, Metric.OKLAB, 0.15, 5).getFirst();
        assertEquals(1, even.ofMost());
        assertEquals(1, even.ofLeast());
        assertTrue(even.deltaE() < 0.01);
        Mix darker = Mixes.find(grey(0.527), parts, Metric.OKLAB, 0.15, 5).getFirst();
        assertEquals("dark", darker.most().key());
        assertEquals(3, darker.ofMost());
        assertEquals(1, darker.ofLeast());
    }

    @Test
    void closeUpOnlyQuietPairsPass() {
        List<Part> parts = List.of(part("dark", 0.45, 0, 0), part("light", 0.65, 0, 0));
        assertEquals(
                1,
                Mixes.find(grey(0.56), parts, Metric.OKLAB, Mixes.contrastAt(0), 5)
                        .size(),
                "from far away the pair fuses");
        assertEquals(
                List.of(),
                Mixes.find(grey(0.56), parts, Metric.OKLAB, Mixes.contrastAt(64), 5),
                "close up it is a chessboard");
        assertEquals(Mixes.NEAR, Mixes.contrastAt(1000));
        assertEquals(Mixes.FAR, Mixes.contrastAt(0));
        assertTrue(Mixes.contrastAt(12) > Mixes.contrastAt(24));
        Part green = part("green", 0.6, 0.08, 145), pink = part("pink", 0.6, 0.08, 325);
        assertEquals(
                List.of(),
                Mixes.find(grey(0.6), List.of(green, pink), Metric.OKLAB, 0.2, 5),
                "opposite hues stand out more than lightness does");
    }

    @Test
    void noMixIsMuchWorseThanTheBestSingleBlock() {
        Random random = new Random(4);
        for (Metric metric : Metric.values()) {
            List<Part> parts = new ArrayList<>();
            for (int i = 0; i < 200; i++)
                parts.add(new Part(i, Color.ofRgb(random.nextInt(0x1000000)), random.nextDouble(0.1)));
            Color target = Color.ofRgb(random.nextInt(0x1000000));
            double single = parts.stream()
                    .mapToDouble(p -> metric.distance(target, p.colour()))
                    .min()
                    .orElseThrow();
            List<Mix> found = Mixes.find(target, parts, metric, Mixes.FAR, 10);
            for (Mix m : found)
                assertTrue(m.deltaE() <= Mixes.SLACK * Math.max(single, metric.justNoticeable()), metric.name());
            assertEquals(found, Mixes.find(target, parts, metric, Mixes.FAR, 10));
        }
    }

    @Test
    void theTileHoldsTheExactShare() {
        for (int[] ratio : new int[][] {{1, 1}, {2, 1}, {3, 1}}) {
            int least = 0;
            for (boolean b : Mixes.tile(ratio[0], ratio[1])) if (b) least++;
            assertEquals(Math.round(32f * ratio[1] / (ratio[0] + ratio[1])), least);
        }
        boolean[] quarter = Mixes.tile(3, 1);
        int touching = 0;
        for (int i = 0; i + 1 < quarter.length; i++)
            if (i % Mixes.TILE_W < Mixes.TILE_W - 1 && quarter[i] && quarter[i + 1]) touching++;
        assertFalse(touching > 2, "the blocks of a quarter are scattered, not clumped");
    }
}
