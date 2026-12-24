package dev.chromastudio.core.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.chromastudio.core.color.Oklab;
import dev.chromastudio.core.export.House.Cell;
import dev.chromastudio.core.export.House.Part;
import dev.chromastudio.core.export.House.Role;
import dev.chromastudio.core.export.House.Shape;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class HouseTest {
    private static final Part STONE_BRICKS = part(0.58, 0, 0, 4, true, false, false),
            PLASTER = part(0.88, 0.005, 0.03, 6, false, false, false),
            DARK_OAK = part(0.33, 0.02, 0.04, 3, true, false, true),
            OAK_LOG = part(0.5, 0.02, 0.06, 2, false, true, true),
            COBBLE = part(0.55, 0, 0, 1, true, false, false);
    private static final Part GLASS = new Part(new Oklab(0.9, 0, 0), 1, false, false, false, false, true, true, false);
    private static final List<Part> COTTAGE = List.of(STONE_BRICKS, PLASTER, DARK_OAK, OAK_LOG, COBBLE, GLASS);

    private static Part part(double l, double a, double b, int weight, boolean stairs, boolean pillar, boolean wood) {
        return new Part(new Oklab(l, a, b), weight, true, stairs, pillar, wood, false, false, wood);
    }

    private static Cell cell(int x, int y, int z) {
        return x < 0 || y < 0 || z < 0 || x >= House.WIDTH || y >= House.HEIGHT || z >= House.DEPTH
                ? null
                : House.at(x, y, z);
    }

    @Test
    void theHouseIsClosedAndUsesEveryRoleAndShape() {
        Set<Role> roles = EnumSet.noneOf(Role.class);
        Set<Shape> shapes = EnumSet.noneOf(Shape.class);
        for (int y = 0; y < House.HEIGHT; y++)
            for (int z = 0; z < House.DEPTH; z++)
                for (int x = 0; x < House.WIDTH; x++) {
                    Cell c = House.at(x, y, z);
                    if (c == null) continue;
                    roles.add(c.role());
                    shapes.add(c.shape());
                }
        assertEquals(EnumSet.allOf(Role.class), roles);
        assertEquals(EnumSet.allOf(Shape.class), shapes);

        Set<List<Integer>> outside = new HashSet<>();
        List<List<Integer>> open = new ArrayList<>(List.of(List.of(-1, 0, -1)));
        while (!open.isEmpty()) {
            List<Integer> at = open.removeLast();
            int x = at.get(0), y = at.get(1), z = at.get(2);
            if (x < -1
                    || y < 0
                    || z < -1
                    || x > House.WIDTH
                    || y > House.HEIGHT
                    || z > House.DEPTH
                    || cell(x, y, z) != null
                    || !outside.add(at)) continue;
            for (int[] d : new int[][] {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}})
                open.add(List.of(x + d[0], y + d[1], z + d[2]));
        }
        assertTrue(!outside.contains(List.of(5, 2, 4)), "no gap leads into the room");
    }

    @Test
    void eachBlockGetsThePartItSuits() {
        Map<Role, Integer> cast = House.cast(COTTAGE, Map.of(), 0);
        assertEquals(
                Map.of(
                        Role.WALL,
                        1,
                        Role.ROOF,
                        2,
                        Role.FRAME,
                        3,
                        Role.BASE,
                        cast.get(Role.BASE),
                        Role.WINDOW,
                        5,
                        Role.DOOR,
                        3),
                cast);
        assertTrue(Set.of(0, 4).contains(cast.get(Role.BASE)), "stone carries the house");
    }

    @Test
    void aPlayersChoiceHoldsThroughRerolls() {
        Set<Map<Role, Integer>> casts = new HashSet<>();
        for (long seed = 0; seed < 40; seed++) {
            Map<Role, Integer> cast = House.cast(COTTAGE, Map.of(Role.WALL, 0, Role.WINDOW, 3), seed);
            assertEquals(0, cast.get(Role.WALL));
            assertEquals(5, cast.get(Role.WINDOW), "a log can't be a window");
            casts.add(cast);
        }
        assertTrue(casts.size() > 1, "a reroll changes the rest");
    }

    @Test
    void oneBlockStillMakesAHouse() {
        Map<Role, Integer> cast = House.cast(List.of(COBBLE), Map.of(), 0);
        assertEquals(Map.of(Role.WALL, 0, Role.ROOF, 0, Role.FRAME, 0, Role.BASE, 0), cast);
        assertEquals(Map.of(Role.WINDOW, 0), House.cast(List.of(GLASS), Map.of(), 0));
        assertEquals(Map.of(), House.cast(List.of(), Map.of(), 0));
    }

    @Test
    void onlyLookalikesAreMixedIntoAWall() {
        List<Part> parts = List.of(
                STONE_BRICKS,
                part(0.6, 0, 0, 2, false, false, false),
                part(0.62, 0.01, 0, 1, false, false, false),
                DARK_OAK,
                PLASTER);
        Map<Role, Integer> cast = Map.of(Role.WALL, 0, Role.ROOF, 3, Role.FRAME, 3, Role.BASE, 4);
        List<Integer> mix = House.mix(parts, cast, Role.WALL);
        assertEquals(List.of(0, 1, 2), mix);
        assertEquals(List.of(4), House.mix(parts, cast, Role.BASE));
        assertEquals(List.of(3), House.mix(parts, cast, Role.ROOF));
        int[] counts = new int[5];
        for (int i = 0; i < 3000; i++) counts[House.pick(parts, mix, 7, i % 50, i / 50, 0)]++;
        assertTrue(counts[0] > counts[1] && counts[1] > counts[2] && counts[2] > 0, "shares follow the weights");
        assertNotEquals(
                House.pick(parts, mix, 0, 0, 0, 0)
                        + House.pick(parts, mix, 0, 1, 0, 0) * 10
                        + House.pick(parts, mix, 0, 2, 0, 0) * 100
                        + House.pick(parts, mix, 0, 3, 0, 0) * 1000,
                1111);
    }
}
