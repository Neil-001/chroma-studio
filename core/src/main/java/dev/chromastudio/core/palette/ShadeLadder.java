package dev.chromastudio.core.palette;

import dev.chromastudio.core.color.Color;
import dev.chromastudio.core.color.Metric;
import dev.chromastudio.core.color.Oklab;
import dev.chromastudio.core.color.Oklch;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class ShadeLadder {
    private ShadeLadder() {}

    static final int SIDE = 4;
    static final double DARKEST = 0.12, LIGHTEST = 0.97, LEAST_STEP = 0.3, FARTHEST = 0.13;

    public static List<Object> of(Gradient.Candidate anchor, List<Gradient.Candidate> others, double step) {
        double least = LEAST_STEP * step;
        Oklch start = anchor.distribution().mean().oklch();
        List<Oklch> ideal = new ArrayList<>();
        int at = 0;
        for (int i = -SIDE; i <= SIDE; i++) {
            double l = start.l() + i * step;
            if (i != 0 && (l < DARKEST || l > LIGHTEST)) continue;
            if (i == 0) at = ideal.size();
            ideal.add(start.withL(l));
        }
        List<Gradient.Candidate> pool = new ArrayList<>(List.of(anchor));
        for (Gradient.Candidate c : others) if (!c.key().equals(anchor.key())) pool.add(c);
        while (ideal.size() > pool.size()) {
            if (at >= ideal.size() - at) {
                ideal.removeFirst();
                at--;
            } else ideal.removeLast();
        }
        List<Gradient.Candidate> steps = Gradient.solve(
                        ideal, pool, Metric.OKLAB, GradientFit.SMOOTH, Map.of(at, anchor.key()))
                .steps();
        List<Object> ladder = new ArrayList<>(List.of(anchor.key()));
        double last = start.l();
        for (int i = at + 1; i < steps.size(); i++) {
            Oklab look = look(steps.get(i));
            if (look.l() < last + least || off(look, ideal.get(i)) > FARTHEST) continue;
            ladder.addLast(steps.get(i).key());
            last = look.l();
        }
        last = start.l();
        for (int i = at - 1; i >= 0; i--) {
            Oklab look = look(steps.get(i));
            if (look.l() > last - least || off(look, ideal.get(i)) > FARTHEST) continue;
            ladder.addFirst(steps.get(i).key());
            last = look.l();
        }
        return List.copyOf(ladder);
    }

    private static Oklab look(Gradient.Candidate c) {
        return c.distribution().mean().oklab();
    }

    private static double off(Oklab look, Oklch ideal) {
        return look.distance(Color.ofOklch(ideal).oklab());
    }
}
