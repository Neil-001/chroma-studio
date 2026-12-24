package dev.chromastudio.core.export;

import dev.chromastudio.core.color.Oklab;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class House {
    private House() {}

    public enum Role {
        WALL,
        FRAME,
        ROOF,
        BASE,
        WINDOW,
        DOOR
    }

    public enum Shape {
        CUBE,
        POST,
        BEAM,
        RAFTER,
        FRONT_SLOPE,
        BACK_SLOPE,
        RIDGE,
        STEP,
        PANE,
        SIDE_PANE,
        DOOR_BOTTOM,
        DOOR_TOP
    }

    public record Cell(Role role, Shape shape) {}

    public record Part(
            Oklab colour,
            int weight,
            boolean cube,
            boolean stairs,
            boolean pillar,
            boolean wood,
            boolean unruly,
            boolean glass,
            boolean door) {
        public boolean plays(Role role) {
            return switch (role) {
                case WALL, FRAME, ROOF, BASE -> cube;
                case WINDOW -> glass;
                case DOOR -> door;
            };
        }
    }

    public static final int WIDTH = 11, HEIGHT = 10, DEPTH = 9;
    private static final int LEFT = 1,
            RIGHT = 9,
            FRONT = 1,
            BACK = 7,
            EAVES = 4,
            RIDGE = 4,
            DOOR_X = 3,
            CHIMNEY_X = 8,
            CHIMNEY_Z = 3;
    private static final int CONSIDERED = 14;
    static final double BLENDS = 0.09, REROLL = 0.5;
    private static final double MOST_MIXED = 0.45;

    public static @Nullable Cell at(int x, int y, int z) {
        if (x == CHIMNEY_X && z == CHIMNEY_Z && y >= slope(z)) return new Cell(Role.BASE, Shape.CUBE);
        if (y == slope(z))
            return new Cell(Role.ROOF, z == RIDGE ? Shape.RIDGE : z < RIDGE ? Shape.FRONT_SLOPE : Shape.BACK_SLOPE);
        if (y == 0 && x == DOOR_X && z == FRONT - 1) return new Cell(Role.BASE, Shape.STEP);
        if (x < LEFT || x > RIGHT || z < FRONT || z > BACK) return null;
        if (y == 0) return new Cell(Role.BASE, Shape.CUBE);
        boolean gable = x == LEFT || x == RIGHT, face = z == FRONT || z == BACK;
        if (!gable && !face) return null;
        if (y > EAVES)
            return gable && y < slope(z)
                    ? z == RIDGE && y == EAVES + 2
                            ? new Cell(Role.WINDOW, Shape.SIDE_PANE)
                            : new Cell(Role.WALL, Shape.CUBE)
                    : null;
        if (gable && face) return new Cell(Role.FRAME, Shape.POST);
        if (y == EAVES) return new Cell(Role.FRAME, face ? Shape.BEAM : Shape.RAFTER);
        if (z == FRONT && x == DOOR_X && y <= 2)
            return new Cell(Role.DOOR, y == 1 ? Shape.DOOR_BOTTOM : Shape.DOOR_TOP);
        if (y >= 2 && (z == FRONT ? x == 6 || x == 7 : z == BACK ? x == 3 || x == 7 : z == RIDGE))
            return new Cell(Role.WINDOW, face ? Shape.PANE : Shape.SIDE_PANE);
        return new Cell(Role.WALL, Shape.CUBE);
    }

    private static int slope(int z) {
        return EAVES + Math.min(z, 2 * RIDGE - z);
    }

    public static Map<Role, Integer> cast(List<Part> parts, Map<Role, Integer> chosen, long seed) {
        Map<Role, Integer> out = new EnumMap<>(Role.class);
        chosen.forEach((role, i) -> {
            if (i >= 0 && i < parts.size() && parts.get(i).plays(role)) out.put(role, i);
        });
        int window = heaviest(parts, Role.WINDOW);
        if (window >= 0) out.putIfAbsent(Role.WINDOW, window);
        List<Integer> cubes = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) if (parts.get(i).cube) cubes.add(i);
        cubes.sort((a, b) -> Integer.compare(parts.get(b).weight, parts.get(a).weight));
        if (cubes.size() > CONSIDERED) cubes.subList(CONSIDERED, cubes.size()).clear();
        if (!cubes.isEmpty()) {
            int most = parts.get(cubes.getFirst()).weight;
            List<Integer> walls = allowed(out, Role.WALL, cubes),
                    roofs = allowed(out, Role.ROOF, cubes),
                    frames = allowed(out, Role.FRAME, cubes),
                    bases = allowed(out, Role.BASE, cubes);
            double best = Double.NEGATIVE_INFINITY;
            int[] cast = new int[4];
            for (int wall : walls)
                for (int roof : roofs) {
                    double sofar = wall(parts.get(wall), most)
                            + roof(parts.get(roof), parts.get(wall))
                            + luck(seed, wall, 0)
                            + luck(seed, roof, 1)
                            - (roof == wall ? 2 : 0);
                    for (int frame : frames)
                        for (int base : bases) {
                            double score = sofar
                                    + frame(parts.get(frame), parts.get(wall))
                                    + base(parts.get(base), parts.get(wall))
                                    + luck(seed, frame, 2)
                                    + luck(seed, base, 3)
                                    - (frame == wall ? 1.5 : 0)
                                    - (frame == roof ? 0.4 : 0)
                                    - (base == wall ? 0.8 : 0)
                                    - (base == roof ? 0.4 : 0)
                                    - (base == frame ? 0.3 : 0);
                            if (score <= best) continue;
                            best = score;
                            cast = new int[] {wall, roof, frame, base};
                        }
                }
            out.put(Role.WALL, cast[0]);
            out.put(Role.ROOF, cast[1]);
            out.put(Role.FRAME, cast[2]);
            out.put(Role.BASE, cast[3]);
        }
        if (!out.containsKey(Role.DOOR)) {
            for (Role like : List.of(Role.FRAME, Role.ROOF, Role.WALL))
                if (out.containsKey(like) && parts.get(out.get(like)).door) out.putIfAbsent(Role.DOOR, out.get(like));
            int any = heaviest(parts, Role.DOOR);
            if (any >= 0) out.putIfAbsent(Role.DOOR, any);
        }
        return out;
    }

    private static List<Integer> allowed(Map<Role, Integer> chosen, Role role, List<Integer> cubes) {
        return chosen.containsKey(role) ? List.of(chosen.get(role)) : cubes;
    }

    private static int heaviest(List<Part> parts, Role role) {
        int best = -1;
        for (int i = 0; i < parts.size(); i++)
            if (parts.get(i).plays(role) && (best < 0 || parts.get(i).weight > parts.get(best).weight)) best = i;
        return best;
    }

    private static double wall(Part p, int most) {
        return 2.0 * p.weight / most + 0.6 * lightness(p) - 1.5 * chroma(p) - (p.unruly ? 1 : 0) - (p.pillar ? 0.3 : 0);
    }

    private static double roof(Part p, Part wall) {
        double darker = lightness(wall) - lightness(p);
        return 4 * Math.min(0.5, apart(p, wall))
                + (darker > 0.05 ? 0.3 : 0)
                + (p.stairs ? 0.8 : 0)
                - (p.unruly ? 1 : 0)
                - (p.pillar ? 0.5 : 0);
    }

    private static double frame(Part p, Part wall) {
        return 4 * Math.min(0.25, apart(p, wall)) + (p.pillar ? 0.7 : 0) + (p.wood ? 0.4 : 0) - (p.unruly ? 1 : 0);
    }

    private static double base(Part p, Part wall) {
        return (lightness(p) <= lightness(wall) ? 0.3 : 0)
                + 2 * Math.min(0.12, apart(p, wall))
                - 3 * chroma(p)
                - (p.wood ? 0.7 : 0)
                - (p.unruly ? 1 : 0);
    }

    private static double lightness(Part p) {
        return p.colour == null ? 0.5 : p.colour.l();
    }

    private static double chroma(Part p) {
        return p.colour == null ? 0 : Math.hypot(p.colour.a(), p.colour.b());
    }

    static double apart(Part a, Part b) {
        return a.colour == null || b.colour == null ? 0 : a.colour.distance(b.colour);
    }

    private static double luck(long seed, int part, int role) {
        return seed == 0 ? 0 : 2 * REROLL * unit(seed, part, role, 0);
    }

    public static List<Integer> mix(List<Part> parts, Map<Role, Integer> cast, Role role) {
        Integer lead = cast.get(role);
        if (lead == null) return List.of();
        List<Integer> out = new ArrayList<>(List.of(lead));
        if (role != Role.WALL && role != Role.BASE) return out;
        for (int i = 0; i < parts.size(); i++) {
            Part p = parts.get(i);
            if (p.cube
                    && !p.unruly
                    && !p.pillar
                    && !cast.containsValue(i)
                    && p.wood == parts.get(lead).wood
                    && p.colour != null
                    && apart(p, parts.get(lead)) <= BLENDS
                    && nearer(parts, cast, i) == role) out.add(i);
        }
        return out;
    }

    private static Role nearer(List<Part> parts, Map<Role, Integer> cast, int part) {
        Integer wall = cast.get(Role.WALL), base = cast.get(Role.BASE);
        if (wall == null || base == null) return wall == null ? Role.BASE : Role.WALL;
        return apart(parts.get(part), parts.get(wall)) <= apart(parts.get(part), parts.get(base))
                ? Role.WALL
                : Role.BASE;
    }

    public static int pick(List<Part> parts, List<Integer> mix, long seed, int x, int y, int z) {
        int lead = mix.getFirst();
        double others = 0;
        for (int i = 1; i < mix.size(); i++) others += parts.get(mix.get(i)).weight;
        if (others == 0) return lead;
        double share = Math.min(MOST_MIXED, others / (others + parts.get(lead).weight)),
                at = unit(seed, x, y, z) / share;
        for (int i = 1; i < mix.size(); i++) {
            at -= parts.get(mix.get(i)).weight / others;
            if (at < 0) return mix.get(i);
        }
        return lead;
    }

    private static double unit(long seed, int x, int y, int z) {
        long h = seed + x * 0x9E3779B97F4A7C15L + y * 0xC2B2AE3D27D4EB4FL + z * 0x165667B19E3779F9L;
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
        return ((h ^ h >>> 31) >>> 11) * 0x1.0p-53;
    }
}
