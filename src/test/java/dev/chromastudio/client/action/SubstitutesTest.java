package dev.chromastudio.client.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.chromastudio.client.index.BlockIndex;
import dev.chromastudio.client.index.Entry;
import dev.chromastudio.client.index.TestIndex;
import dev.chromastudio.core.color.Color;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SubstitutesTest {
    private static Substitutes substitutes;

    @BeforeAll
    static void loadGame() {
        TestIndex.loadGame();
        Map<String, String> sprites = new LinkedHashMap<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
            if (TestIndex.resources()
                    .getResource(ResourceLocation.withDefaultNamespace("textures/block/" + path + ".png"))
                    .isPresent()) sprites.put(path, "block/" + path);
        }
        for (String wood : List.of("oak", "spruce", "birch", "cherry", "dark_oak", "crimson"))
            sprites.put(wood + "_stairs", "block/" + wood + "_planks");
        sprites.put("dirt_path", "block/dirt_path_top");
        TestIndex.index(sprites);
        substitutes = new Substitutes(BlockIndex.get().entries());
    }

    private static List<String> closest(String missing, String hex, String... taken) {
        return substitutes
                .closest(missing, hex == null ? null : Color.ofRgb(Integer.parseInt(hex, 16)), Set.of(taken), 3)
                .stream()
                .map(e -> e.id().substring(10))
                .toList();
    }

    @Test
    void aRenamedBlockIsFoundThroughTheGamesOwnRenames() {
        assertEquals("short_grass", closest("minecraft:grass", null).getFirst());
        assertEquals("dirt_path", closest("minecraft:grass_path", "8F7141").getFirst());
        assertEquals(
                "oak_log",
                closest("minecraft:oak_log", null).getFirst(),
                "a block whose saved properties no longer exist");
    }

    @Test
    void aBlockFromANewerGameIsFoundByItsName() {
        assertEquals("chain", closest("minecraft:iron_chain", null).getFirst());
    }

    @Test
    void aModdedBlockIsMatchedByColourAndShape() {
        assertEquals("red_concrete", closest("mod:scarlet_panel", "8E2121").getFirst());
        assertEquals("cherry_stairs", closest("mod:blossom_stairs", "E2B2AC").getFirst());
        assertTrue(closest("create:cut_andesite", null).getFirst().contains("andesite"));
        assertFalse(
                closest("mod:scarlet_panel", "8E2121", "minecraft:red_concrete").contains("red_concrete"),
                "a block already in the palette isn't offered again");
    }

    @Test
    void nothingIsOfferedWithoutAColourOrAFamiliarName() {
        assertEquals(List.of(), closest("mod:zorblax", null));
    }

    @Test
    void offersStayAsBuilt() {
        for (Entry e : substitutes.closest("mod:dune", Color.ofRgb(0xDBCFA3), Set.of(), 5))
            assertTrue(e.quirks().isEmpty(), e.id());
    }
}
