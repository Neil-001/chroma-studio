package dev.chromastudio.core.palette;

import dev.chromastudio.core.color.Color;
import dev.chromastudio.core.color.Distribution;
import dev.chromastudio.core.color.Metric;
import dev.chromastudio.core.color.Oklab;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Mixes {
    private Mixes() {}

    public static final int TILE_W = 8, TILE_H = 4;
    static final double LEAST_CONTRAST = 0.012, NEAR = 0.05, FAR = 0.25, SLACK = 1.5;
    public static final double PIXEL_CONTRAST = 1.6;
    private static final int[][] RATIOS = {{1, 1}, {2, 1}, {1, 2}, {3, 1}, {1, 3}};
    private static final int USES = 2;

    public record Part(Object key, Color colour, double spread) {}

    public record Mix(Part most, Part least, int ofMost, int ofLeast, Color colour, double deltaE, double contrast) {}

    public static double contrastAt(double pixelsPerBlock) {
        return pixelsPerBlock <= 0 ? FAR : Math.clamp(PIXEL_CONTRAST / pixelsPerBlock, NEAR, FAR);
    }

    public static List<Mix> find(Color target, List<Part> parts, Metric metric, double contrast, int limit) {
        List<Part> near = new ArrayList<>();
        double single = Double.POSITIVE_INFINITY;
        for (Part p : parts) {
            single = Math.min(single, metric.distance(target, p.colour));
            if (contrast(target.oklab(), p.colour.oklab()) <= contrast + Metric.OKLAB.justNoticeable()) near.add(p);
        }
        double allowed = SLACK * Math.max(single, metric.justNoticeable());
        record Scored(Mix mix, double score) {}
        List<Scored> found = new ArrayList<>();
        for (int i = 0; i < near.size(); i++) {
            for (int j = i + 1; j < near.size(); j++) {
                Part a = near.get(i), b = near.get(j);
                double apart = contrast(a.colour.oklab(), b.colour.oklab());
                if (apart > contrast || apart < LEAST_CONTRAST) continue;
                Mix best = null;
                for (int[] ratio : RATIOS) {
                    Color mixed = mixed(a.colour, ratio[0], b.colour, ratio[1]);
                    double d = metric.distance(target, mixed);
                    if (d > allowed || best != null && d >= best.deltaE) continue;
                    best = ratio[0] >= ratio[1]
                            ? new Mix(a, b, ratio[0], ratio[1], mixed, d, apart)
                            : new Mix(b, a, ratio[1], ratio[0], mixed, d, apart);
                }
                if (best != null)
                    found.add(new Scored(
                            best,
                            best.deltaE / metric.justNoticeable()
                                    + apart / contrast
                                    + Math.abs(a.spread - b.spread) / NEAR));
            }
        }
        found.sort(Comparator.comparingDouble(Scored::score));
        Map<Object, Integer> uses = new HashMap<>();
        List<Mix> out = new ArrayList<>();
        for (Scored s : found) {
            if (out.size() >= limit) break;
            Object a = s.mix.most.key, b = s.mix.least.key;
            if (uses.getOrDefault(a, 0) >= USES || uses.getOrDefault(b, 0) >= USES) continue;
            uses.merge(a, 1, Integer::sum);
            uses.merge(b, 1, Integer::sum);
            out.add(s.mix);
        }
        return List.copyOf(out);
    }

    static double contrast(Oklab a, Oklab b) {
        double l = a.l() - b.l(), x = 2 * (a.a() - b.a()), y = 2 * (a.b() - b.b());
        return Math.sqrt(l * l + x * x + y * y);
    }

    static Color mixed(Color a, int ofA, Color b, int ofB) {
        return Distribution.of(List.of(a, b), List.of((double) ofA, (double) ofB))
                .mean();
    }

    public static boolean[] tile(int ofMost, int ofLeast) {
        Integer[] order = new Integer[TILE_W * TILE_H];
        Arrays.setAll(order, i -> i);
        Arrays.sort(order, Comparator.comparingDouble(i -> GradientLine.dither(i % TILE_W, i / TILE_W, 0)));
        boolean[] least = new boolean[order.length];
        int n = Math.round((float) order.length * ofLeast / (ofMost + ofLeast));
        for (int i = 0; i < n; i++) least[order[i]] = true;
        return least;
    }
}
