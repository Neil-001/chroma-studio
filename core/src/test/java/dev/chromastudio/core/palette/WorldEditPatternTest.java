package dev.chromastudio.core.palette;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class WorldEditPatternTest {
    private static Palette palette(PaletteEntry... entries) {
        Palette p = new Palette("Test");
        p.entries.addAll(List.of(entries));
        return p;
    }

    private static PaletteEntry block(String name, int weight) {
        return new PaletteEntry("minecraft:" + name, "", weight);
    }

    private static final Palette WEIGHTED = palette(block("stone", 7), block("andesite", 3));

    @Test
    void equalWeightsNeedNoPercentages() {
        assertEquals("stone,andesite", WorldEditPattern.of(palette(block("stone", 1), block("andesite", 1))));
        assertEquals("stone", WorldEditPattern.of(palette(block("stone", 1))));
        assertEquals("", WorldEditPattern.of(palette()));
    }

    @Test
    void weightsBecomePercentages() {
        assertEquals("70%stone,30%andesite", WorldEditPattern.of(WEIGHTED));
        assertEquals("100%stone", WorldEditPattern.of(palette(block("stone", 5))));
        assertEquals("50%stone,50%andesite", WorldEditPattern.of(palette(block("stone", 2), block("andesite", 2))));
    }

    @Test
    void namespacesAndPropertiesAreWrittenAsWorldEditReadsThem() {
        assertEquals(
                "75%oak_log[axis=y],25%create:andesite_casing",
                WorldEditPattern.of(palette(
                        new PaletteEntry("minecraft:oak_log", "axis=y", 3),
                        new PaletteEntry("create:andesite_casing", "", 1))));
        assertEquals(
                "oak_stairs[facing=north,half=top],stone",
                WorldEditPattern.of(
                        palette(new PaletteEntry("minecraft:oak_stairs", "facing=north,half=top"), block("stone", 1))));
    }

    @Test
    void percentagesSumToAHundredByLargestRemainder() {
        assertEquals("34%a,33%b,33%c", WorldEditPattern.of(palette(block("a", 2), block("b", 2), block("c", 2))));
        assertEquals("14%a,29%b,57%c", WorldEditPattern.of(palette(block("a", 1), block("b", 2), block("c", 4))));
        assertEquals("17%a,83%b", WorldEditPattern.of(palette(block("a", 1), block("b", 5))));
    }

    @Test
    void aRareEntryStillGetsOnePercent() {
        assertEquals("1%a,99%b", WorldEditPattern.of(palette(block("a", 1), block("b", 999))));
    }

    @Test
    void pastAHundredEntriesTheWeightsStandIn() {
        List<PaletteEntry> many = new ArrayList<>();
        for (int i = 0; i < 101; i++) many.add(block("b" + i, i == 0 ? 2 : 1));
        String pattern = WorldEditPattern.of(palette(many.toArray(new PaletteEntry[0])));
        assertTrue(pattern.startsWith("2%b0,1%b1,1%b2,"), pattern);
        assertTrue(pattern.endsWith(",1%b100"), pattern);
    }

    private static String command(String before, String after) {
        return WorldEditPattern.text(WorldEditPattern.pieces(before, WEIGHTED, after));
    }

    @Test
    void thePatternGoesBetweenTheTypedParts() {
        assertEquals("//set 70%stone,30%andesite", command("//set", ""));
        assertEquals("//replace dirt,grass_block 70%stone,30%andesite", command(" //replace dirt,grass_block ", " "));
        assertEquals("//sphere 70%stone,30%andesite 5", command("//sphere", "5"));
        assertEquals("/br c 70%stone,30%andesite 3 8", command("/br c", " 3 8 "));
    }

    @Test
    void piecesMarkEachPartOfTheCommand() {
        List<WorldEditPattern.Piece> pieces = WorldEditPattern.pieces(
                "//replace dirt,,sand",
                palette(new PaletteEntry("minecraft:oak_stairs", "facing=north,half=top", 3), block("stone", 1)),
                "-h 5");
        assertEquals(
                List.of(
                        new WorldEditPattern.Piece(WorldEditPattern.Kind.COMMAND, "//replace"),
                        new WorldEditPattern.Piece(WorldEditPattern.Kind.SEPARATOR, " "),
                        new WorldEditPattern.Piece(WorldEditPattern.Kind.ARGUMENT, "dirt"),
                        new WorldEditPattern.Piece(WorldEditPattern.Kind.SEPARATOR, ","),
                        new WorldEditPattern.Piece(WorldEditPattern.Kind.SEPARATOR, ","),
                        new WorldEditPattern.Piece(WorldEditPattern.Kind.ARGUMENT, "sand"),
                        new WorldEditPattern.Piece(WorldEditPattern.Kind.SEPARATOR, " "),
                        new WorldEditPattern.Piece(WorldEditPattern.Kind.SHARE, "75%"),
                        new WorldEditPattern.Piece(WorldEditPattern.Kind.BLOCK, "oak_stairs[facing=north,half=top]"),
                        new WorldEditPattern.Piece(WorldEditPattern.Kind.SEPARATOR, ","),
                        new WorldEditPattern.Piece(WorldEditPattern.Kind.SHARE, "25%"),
                        new WorldEditPattern.Piece(WorldEditPattern.Kind.BLOCK, "stone"),
                        new WorldEditPattern.Piece(WorldEditPattern.Kind.SEPARATOR, " "),
                        new WorldEditPattern.Piece(WorldEditPattern.Kind.ARGUMENT, "-h"),
                        new WorldEditPattern.Piece(WorldEditPattern.Kind.SEPARATOR, " "),
                        new WorldEditPattern.Piece(WorldEditPattern.Kind.ARGUMENT, "5")),
                pieces);
    }

    @Test
    void whatCannotBeBuiltIsRefused() {
        for (String before : List.of("", " ", "//", "set", "// set"))
            assertThrows(IllegalArgumentException.class, () -> command(before, ""), before);
        assertThrows(IllegalArgumentException.class, () -> WorldEditPattern.pieces("//set", palette(), ""));
    }
}
