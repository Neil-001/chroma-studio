package dev.chromastudio.client.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.chromastudio.client.BiomeMode;
import dev.chromastudio.client.FaceChoice;
import dev.chromastudio.client.ModSettings;
import dev.chromastudio.client.index.BlockIndex;
import dev.chromastudio.client.index.Entry;
import dev.chromastudio.client.index.Kind;
import dev.chromastudio.client.index.Quirk;
import dev.chromastudio.client.index.TestIndex;
import dev.chromastudio.client.ui.tabs.MatchFilters;
import dev.chromastudio.client.ui.tabs.MatchState;
import dev.chromastudio.core.color.Scale;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ShadeScrollTest {
    @BeforeAll
    static void loadGame() {
        TestIndex.loadGame();
        Map<String, String> sprites = new LinkedHashMap<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
            if (Kind.of(block.defaultBlockState()) == Kind.FULL
                    && TestIndex.resources()
                            .getResource(ResourceLocation.withDefaultNamespace("textures/block/" + path + ".png"))
                            .isPresent()) sprites.put(path, "block/" + path);
        }
        sprites.put("oak_stairs", "block/oak_planks");
        sprites.put("spruce_stairs", "block/spruce_planks");
        sprites.put("birch_stairs", "block/birch_planks");
        TestIndex.index(sprites);
    }

    @BeforeEach
    @AfterEach
    void usualFilters() {
        ModSettings.reset();
        MatchState.resetFilters();
    }

    private static List<Entry> ladder(String path) {
        return ShadeScroll.ladder(
                BlockIndex.get().statesOf(TestIndex.block(path)).getFirst(), Scale.T8);
    }

    private static List<String> names(List<Entry> ladder) {
        return ladder.stream().map(e -> e.id().substring(10)).toList();
    }

    @Test
    void everyColourGoesLighterAndDarker() {
        for (String colour : List.of(
                "red",
                "orange",
                "yellow",
                "lime",
                "green",
                "cyan",
                "light_blue",
                "blue",
                "purple",
                "magenta",
                "pink",
                "brown",
                "gray",
                "light_gray")) {
            for (String kind : List.of("_concrete", "_wool", "_terracotta")) {
                List<Entry> ladder = ladder(colour + kind);
                int at = names(ladder).indexOf(colour + kind);
                assertTrue(at > 0 && at < ladder.size() - 1, colour + kind + " stops short in " + names(ladder));
                for (int i = 1; i < ladder.size(); i++)
                    assertTrue(lightness(ladder.get(i)) > lightness(ladder.get(i - 1)), names(ladder) + " climbs");
            }
        }
    }

    private static double lightness(Entry e) {
        return PaletteBlocks.stats(e).mean(Scale.T1).oklab().l();
    }

    @Test
    void aShapeStaysItsShape() {
        assertEquals(List.of("spruce_stairs", "oak_stairs", "birch_stairs"), names(ladder("oak_stairs")));
        assertEquals(
                1,
                ladder("stone").stream()
                        .filter(e -> e.id().equals("minecraft:stone"))
                        .count());
        assertTrue(
                ladder("stone").stream()
                        .allMatch(e ->
                                Collections.disjoint(e.quirks(), Set.of(Quirk.FALLS, Quirk.CHANGES, Quirk.REACTS))),
                "nothing that falls, melts or reacts");
    }

    @Test
    void theLadderKeepsToMatchsFilters() {
        MatchFilters filters = MatchState.filters();
        filters.kind = Kind.STAIRS;
        filters.fullCube = true;
        assertTrue(ladder("stone").size() > 1, "the held block decides the shape");
        assertEquals(3, ladder("oak_stairs").size());
        filters.lightnessMax = 0.6;
        List<Entry> dark = ladder("stone");
        assertTrue(
                dark.stream().skip(1).allMatch(e -> e.id().equals("minecraft:stone") || lightness(e) < 0.62),
                names(dark) + " keeps to the lightness range");
        filters.lightnessMax = 1;
        filters.quirksOut.clear();
        List<Entry> sands = ladder("sand");
        assertTrue(BlockIndex.get()
                .statesOf(TestIndex.block("sand"))
                .getFirst()
                .quirks()
                .contains(Quirk.FALLS));
        assertTrue(
                filters
                        .shapedLike(
                                sands.getFirst(),
                                BlockIndex.get(),
                                PaletteBlocks.face(),
                                Scale.T8,
                                PaletteBlocks.tint())
                        .stream()
                        .anyMatch(e -> e.id().equals("minecraft:gravel")));
    }

    @Test
    void aBiggerStepSpreadsTheShades() {
        Map<Integer, Double> spread = new LinkedHashMap<>();
        for (int step : List.of(2, 7, 20)) {
            ModSettings.shadeStep = step;
            for (String colour : List.of("red", "green", "blue", "gray", "brown")) {
                List<Entry> ladder = ladder(colour + "_concrete");
                assertTrue(ladder.size() > 1, colour + " has no shades " + step + " apart");
                for (int i = 1; i < ladder.size(); i++)
                    assertTrue(lightness(ladder.get(i)) > lightness(ladder.get(i - 1)), names(ladder) + " climbs");
                spread.merge(
                        step,
                        (lightness(ladder.getLast()) - lightness(ladder.getFirst())) / (ladder.size() - 1),
                        Double::sum);
            }
        }
        assertTrue(spread.get(2) < spread.get(7) && spread.get(7) < spread.get(20), spread + " grows with the step");
    }

    @Test
    void everyChoiceBehindTheLadderRebuildsIt() {
        List<Runnable> changes = List.of(
                () -> ModSettings.defaultFace = FaceChoice.TOP,
                () -> ModSettings.shadeStep = 3,
                () -> ModSettings.biomeMode = BiomeMode.CHOSEN,
                () -> ModSettings.biome = "minecraft:desert",
                () -> MatchState.filters().quirksOut.add(Quirk.MIXED));
        for (Runnable change : changes) {
            List<Object> before = ShadeScroll.choices(Scale.T8);
            change.run();
            assertNotEquals(before, ShadeScroll.choices(Scale.T8));
        }
        assertNotEquals(ShadeScroll.choices(Scale.T8), ShadeScroll.choices(Scale.T1), "looking from further away");
    }

    @Test
    void itemsThatWouldLoseSomethingAreLeftAlone() {
        DataComponentPatch
                filled =
                        DataComponentPatch.builder()
                                .set(DataComponents.CONTAINER, ItemContainerContents.EMPTY)
                                .build(),
                named =
                        DataComponentPatch.builder()
                                .set(DataComponents.CUSTOM_NAME, Component.literal("Keystone"))
                                .build();
        assertTrue(ShadeScroll.plainBlock(Items.SHULKER_BOX, DataComponentPatch.EMPTY));
        assertFalse(ShadeScroll.plainBlock(Items.SHULKER_BOX, filled));
        assertFalse(ShadeScroll.plainBlock(Items.STONE, named));
        assertFalse(ShadeScroll.plainBlock(Items.DIAMOND_PICKAXE, DataComponentPatch.EMPTY));
    }

    @Test
    void oresStayOutOfPlainLadders() {
        for (String from : List.of("light_blue_concrete", "red_concrete", "green_concrete", "stone"))
            assertTrue(
                    names(ladder(from)).stream().noneMatch(n -> n.endsWith("_ore")),
                    from + " gives " + names(ladder(from)));
    }
}
