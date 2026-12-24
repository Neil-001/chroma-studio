package dev.chromastudio.client.index;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.platform.NativeImage;
import dev.chromastudio.api.BlockMatcher;
import dev.chromastudio.api.ChromaStudioApi;
import dev.chromastudio.client.Abgr;
import dev.chromastudio.client.BiomeMode;
import dev.chromastudio.client.ModSettings;
import dev.chromastudio.client.ui.tabs.MatchFilters;
import dev.chromastudio.client.ui.tabs.MatchState;
import dev.chromastudio.core.color.Badge;
import dev.chromastudio.core.color.Color;
import dev.chromastudio.core.color.Face;
import dev.chromastudio.core.color.Metric;
import dev.chromastudio.core.color.Oklch;
import dev.chromastudio.core.color.Scale;
import dev.chromastudio.core.color.Shading;
import dev.chromastudio.core.color.TextureStats;
import dev.chromastudio.core.color.Tone;
import dev.chromastudio.core.palette.Easing;
import dev.chromastudio.core.palette.Gradient;
import dev.chromastudio.core.palette.GradientFit;
import dev.chromastudio.core.palette.HueArc;
import dev.chromastudio.core.palette.Ramp;
import dev.chromastudio.core.text.MaterialSets;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.SharedConstants;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.VanillaPackResourcesBuilder;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.GrassColor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

class GameIndexTest {
    private static ResourceManager resources;
    private static final Map<String, Sampled> SAMPLED = new java.util.HashMap<>();

    @BeforeAll
    static void loadGame() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        resources = new MultiPackResourceManager(
                PackType.CLIENT_RESOURCES,
                List.of(new VanillaPackResourcesBuilder()
                        .exposeNamespace("minecraft")
                        .pushJarResources()
                        .build(new PackLocationInfo(
                                "vanilla", Component.literal("vanilla"), PackSource.BUILT_IN, Optional.empty()))));
        try (InputStream in = resources.open(ResourceLocation.withDefaultNamespace("textures/colormap/grass.png"));
                NativeImage map = NativeImage.read(in)) {
            int[] pixels = new int[map.getWidth() * map.getHeight()];
            for (int i = 0; i < pixels.length; i++) pixels[i] = Abgr.get(map, i % map.getWidth(), i / map.getWidth());
            GrassColor.init(pixels);
        }
    }

    private static Block block(String path) {
        return BuiltInRegistries.BLOCK
                .getOptional(ResourceLocation.withDefaultNamespace(path))
                .orElseThrow(() -> new AssertionError("No block " + path));
    }

    private static Textures.Frame frame(String sprite) {
        Textures.Frame frame = Textures.read(resources, ResourceLocation.withDefaultNamespace(sprite), true);
        assertNotNull(frame, sprite + " should be readable");
        return frame;
    }

    private static TextureStats stats(String sprite) {
        return frame(sprite).stats();
    }

    private static Sampled sampled(String sprite) {
        return SAMPLED.computeIfAbsent(sprite, s -> new Sampled(frame(s)));
    }

    private static Entry entry(BlockState state, boolean technical, String... sprites) {
        BlockState byDefault = state.getBlock().defaultBlockState();
        FaceLayers[] faces = new FaceLayers[6];
        for (int i = 0; i < 6; i++) {
            String sprite = sprites[sprites.length == 1 ? 0 : i];
            faces[i] =
                    new FaceLayers(List.of(new FaceLayers.Layer("minecraft:" + sprite, sampled(sprite), -1, null, 1)));
        }
        String properties = state == byDefault ? "" : state.toString().replaceAll(".*\\[|]", "");
        return new Entry(
                state, BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), properties, technical, true, faces);
    }

    private static Entry entry(Block block, String... sprites) {
        return entry(block.defaultBlockState(), false, sprites);
    }

    private static BlockIndex index(List<List<Entry>> blocks) {
        Map<BlockState, Entry> byState = new IdentityHashMap<>();
        for (List<Entry> states : blocks) for (Entry e : states) byState.put(e.state(), e);
        BlockIndex.get().adopt(blocks, byState);
        return BlockIndex.get();
    }

    private static Query query() {
        return new Query().tint(TintContext.none()).scale(Scale.T16);
    }

    @Test
    void texturesGetTheBadgeTheyLookLike() {
        assertEquals(Badge.GRAINY, stats("block/stone").badge());
        assertEquals(Badge.FLAT, stats("block/white_concrete").badge());
        assertEquals(Badge.BUSY, stats("block/bookshelf").badge());
        assertEquals(Badge.GRAINY, stats("block/oak_planks").badge());
    }

    @Test
    void knownBlocksHaveTheirColours() {
        Oklch stone = stats("block/stone").mean(Scale.T1).oklch();
        assertEquals(Tone.NEUTRAL, Tone.of(stone), "stone is grey");
        assertEquals(0.59, stone.l(), 0.05);

        Oklch planks = stats("block/oak_planks").mean(Scale.T1).oklch();
        assertEquals(Tone.WARM, Tone.of(planks), "oak planks are warm");
        assertEquals(75, planks.h(), 15);

        Oklch red = stats("block/red_concrete").mean(Scale.T1).oklch();
        assertEquals(25, red.h(), 10, "red concrete is red");
        assertTrue(red.c() > 0.12, "and strongly so");

        TextureStats concrete = stats("block/white_concrete");
        assertEquals(1, concrete.coverage(), 1e-9);
        assertTrue(concrete.mean(Scale.T1).oklch().l() > 0.85);
    }

    @Test
    void grassIsGreyUntilItsBiomeTintsIt() {
        TextureStats top = stats("block/grass_block_top");
        assertTrue(top.mean(Scale.T1).oklch().c() < 0.01, "the texture is drawn in grey");

        BlockState grass = block("grass_block").defaultBlockState();
        TintSource source = TintSource.of(BlockColors.createDefault(), 0);
        assertEquals(TintContext.NO_TINT, TintContext.none().colour(source, grass));
        assertEquals(TintContext.NO_TINT, TintContext.HERE.colour(source, grass), "no world, no tint");
        int plains = TintContext.biome(Biomes.PLAINS).colour(source, grass);
        assertEquals(0x91BD59, plains, "the plains grass colour");
        int swamp = TintContext.biome(Biomes.SWAMP).colour(source, grass);
        assertNotEquals(plains, swamp);

        Oklch green = top.tinted(plains).mean(Scale.T1).oklch();
        assertEquals(130, green.h(), 15, "green in the plains");
        assertTrue(green.c() > 0.08);

        FaceLayers[] faces = new FaceLayers[6];
        for (int i = 0; i < 6; i++) {
            boolean up = i == Face.UP.ordinal();
            faces[i] = new FaceLayers(List.of(
                    up
                            ? new FaceLayers.Layer(
                                    "minecraft:block/grass_block_top", sampled("block/grass_block_top"), 0, source, 1)
                            : new FaceLayers.Layer("minecraft:block/dirt", sampled("block/dirt"), -1, null, 1)));
        }
        Entry entry = new Entry(grass, "minecraft:grass_block", "", false, true, faces);
        assertTrue(entry.tinted());
        assertFalse(entry.sameTextureAllRound());
        assertEquals(top.mean(Scale.T1), entry.face(Face.UP, TintContext.none()).mean(Scale.T1));
        assertEquals(
                top.tinted(plains).mean(Scale.T1),
                entry.face(Face.UP, TintContext.biome(Biomes.PLAINS)).mean(Scale.T1));
        assertSame(
                entry.face(Face.UP, TintContext.biome(Biomes.PLAINS)),
                entry.face(Face.UP, TintContext.biome(Biomes.PLAINS)),
                "kept per tint");
        assertEquals(plains, entry.tint(Face.UP, TintContext.biome(Biomes.PLAINS)));
        assertEquals(TintContext.NO_TINT, entry.tint(Face.DOWN, TintContext.biome(Biomes.PLAINS)));

        List<Integer> across = Tints.tintsAcross(entry, Face.UP);
        assertEquals(Tints.biomes().size(), across.size());
        assertEquals(plains, across.get(Tints.biomes().indexOf(Biomes.PLAINS)));
        assertEquals(across, Tints.tintsAcross(entry, Face.ANY));
        assertTrue(Tints.tintsAcross(entry, Face.DOWN).isEmpty());
        assertTrue(across.stream().distinct().count() > 5, "biomes differ");
    }

    @Test
    void anOverlayLiesOverTheTextureBelow() {
        BlockState grass = block("grass_block").defaultBlockState();
        TintSource source = TintSource.of(BlockColors.createDefault(), 0);
        FaceLayers side = new FaceLayers(List.of(
                new FaceLayers.Layer(
                        "minecraft:block/grass_block_side", sampled("block/grass_block_side"), -1, null, 1),
                new FaceLayers.Layer(
                        "minecraft:block/grass_block_side_overlay",
                        sampled("block/grass_block_side_overlay"),
                        0,
                        source,
                        1)));
        assertEquals("minecraft:block/grass_block_side+minecraft:block/grass_block_side_overlay#0", side.key());
        TextureStats plains = side.sample(grass, TintContext.biome(Biomes.PLAINS)).stats;
        assertEquals(1, plains.coverage(), 1e-9);
        int[] pixels = plains.pixels(Scale.T16);
        assertEquals(130, Color.ofRgb(pixels[0]).oklch().h(), 20);
        assertEquals(Tone.WARM, Tone.of(Color.ofRgb(pixels[255]).oklch()));
        assertTrue(Color.ofRgb(side.sample(grass, TintContext.none()).stats.pixels(Scale.T16)[0])
                        .oklch()
                        .c()
                < 0.01);
    }

    @Test
    void animatedTexturesAreAveragedAndFlagged() {
        Textures.Frame water = frame("block/water_still");
        assertTrue(water.animated());
        assertEquals(256, water.rgb().length);
        assertFalse(frame("block/stone").animated());
        assertTrue(frame("block/water_flow").animated());
        Textures.Frame first =
                Textures.read(resources, ResourceLocation.withDefaultNamespace("block/water_still"), false);
        assertTrue(first.animated());
        assertTrue(first.stats().spread() > water.stats().spread());
        assertNull(Textures.read(resources, ResourceLocation.withDefaultNamespace("block/no_such_texture"), true));
    }

    @Test
    void aSparseCellKeepsItsTrueWeight() {
        double[][] cells = new double[256][4];
        for (double[] cell : cells) {
            cell[0] = 1.0 / 64;
            cell[3] = 1.0 / 64;
        }
        Textures.Frame sparse = Textures.Frame.of(cells, false);
        assertEquals(1.0 / 64, sparse.stats().coverage(), 1e-4);
        assertEquals(0xFF0000, sparse.stats().mean(Scale.T1).rgb());
        for (double[] cell : cells) cell[3] = cell[0] = 0;
        cells[0][0] = cells[0][3] = 0.5;
        cells[1][0] = cells[1][3] = 0.001;
        assertEquals(
                (0.5 + 0.001) / 256, Textures.Frame.of(cells, false).stats().coverage(), 1e-5);
        assertEquals(1, frame("block/stone").stats().coverage(), 0);
        assertEquals(180 / 255.0, frame("block/water_still").stats().coverage(), 0.01);
    }

    @Test
    void aFoldedStateKeepsItsOwnTint() {
        Block wire = block("redstone_wire");
        TintSource source = TintSource.of(BlockColors.createDefault(), 0);
        FaceLayers[] faces = new FaceLayers[6];
        for (int i = 0; i < 6; i++) {
            faces[i] = new FaceLayers(List.of(new FaceLayers.Layer(
                    "minecraft:block/white_concrete", sampled("block/white_concrete"), 0, source, 1)));
        }
        Entry entry = new Entry(wire.defaultBlockState(), "minecraft:redstone_wire", "", false, false, faces);
        BlockState powered = wire.defaultBlockState().setValue(BlockStateProperties.POWER, 15);
        Map<BlockState, Entry> byState = new IdentityHashMap<>(Map.of(entry.state(), entry, powered, entry));
        BlockIndex.get().adopt(List.of(List.of(entry)), byState);
        Color white = stats("block/white_concrete").mean(Scale.T1);
        TintContext ownTint = (tintSource, state) -> tintSource.colorInWorld(state, null, null) & 0xFFFFFF;
        assertEquals(
                Optional.of(white.tinted(source.colorInWorld(powered, null, null))),
                BlockIndex.get().colourOf(powered, Face.UP, ownTint));
        assertEquals(
                Optional.of(white.tinted(source.colorInWorld(powered, null, null))),
                BlockIndex.get().colourOf(powered, Face.ANY, ownTint));
        assertEquals(
                Optional.of(white.tinted(source.colorInWorld(wire.defaultBlockState(), null, null))),
                BlockIndex.get().colourOf(wire.defaultBlockState(), Face.UP, ownTint));
        assertNotEquals(
                source.colorInWorld(powered, null, null), source.colorInWorld(wire.defaultBlockState(), null, null));
    }

    @Test
    void theCacheGivesBackWhatWasSaved(@TempDir Path folder) throws Exception {
        Map<String, Textures.Frame> frames = Map.of(
                "minecraft:block/stone",
                frame("block/stone"),
                "minecraft:block/water_still",
                frame("block/water_still"));
        IndexOptions options = IndexOptions.current();
        Path file = TextureCache.file(folder, List.of("vanilla"), List.of("minecraft 26.3"), options);
        assertNotEquals(
                file,
                TextureCache.file(folder, List.of("vanilla", "file/pack.zip"), List.of("minecraft 26.3"), options));
        assertNotEquals(
                file, TextureCache.file(folder, List.of("vanilla"), List.of("minecraft 26.3", "other 1.0"), options));
        assertEquals(file, TextureCache.file(folder, List.of("vanilla"), List.of("minecraft 26.3"), options));

        Path stale = folder.resolve("index-0000000000000000.bin");
        Files.writeString(stale, "old");
        TextureCache.save(file, frames);
        TextureCache.prune(file);
        assertFalse(Files.exists(stale), "other sets' files go");
        Map<String, Textures.Frame> loaded = TextureCache.load(file);
        assertEquals(frames.keySet(), loaded.keySet());
        assertArrayEquals(
                frames.get("minecraft:block/stone").rgb(),
                loaded.get("minecraft:block/stone").rgb());
        assertArrayEquals(
                frames.get("minecraft:block/water_still").alpha(),
                loaded.get("minecraft:block/water_still").alpha());
        assertTrue(loaded.get("minecraft:block/water_still").animated());
        assertEquals(
                frames.get("minecraft:block/stone").stats().spread(),
                loaded.get("minecraft:block/stone").stats().spread());

        Files.writeString(file, "not a cache");
        assertTrue(TextureCache.load(file).isEmpty());
    }

    @Test
    void blocksAreSortedIntoKinds() {
        Map<Block, Kind> expected = Map.ofEntries(
                Map.entry(block("stone"), Kind.FULL),
                Map.entry(block("oak_log"), Kind.FULL),
                Map.entry(block("bookshelf"), Kind.FULL),
                Map.entry(block("copper_grate"), Kind.FULL),
                Map.entry(block("redstone_lamp"), Kind.FULL),
                Map.entry(block("oak_slab"), Kind.SLAB),
                Map.entry(block("oak_stairs"), Kind.STAIRS),
                Map.entry(block("cobblestone_wall"), Kind.WALL),
                Map.entry(block("oak_fence"), Kind.FENCE),
                Map.entry(block("oak_fence_gate"), Kind.FENCE_GATE),
                Map.entry(block("iron_bars"), Kind.PANE),
                Map.entry(block("glass_pane"), Kind.PANE),
                Map.entry(block("red_stained_glass_pane"), Kind.PANE),
                Map.entry(block("oak_trapdoor"), Kind.TRAPDOOR),
                Map.entry(block("iron_door"), Kind.DOOR),
                Map.entry(block("white_carpet"), Kind.CARPET),
                Map.entry(block("moss_carpet"), Kind.CARPET),
                Map.entry(block("glass"), Kind.GLASS),
                Map.entry(block("red_stained_glass"), Kind.GLASS),
                Map.entry(block("tinted_glass"), Kind.GLASS),
                Map.entry(block("oak_leaves"), Kind.LEAVES),
                Map.entry(block("azalea_leaves"), Kind.LEAVES),
                Map.entry(block("poppy"), Kind.PLANT),
                Map.entry(block("short_grass"), Kind.PLANT),
                Map.entry(block("oak_sapling"), Kind.PLANT),
                Map.entry(block("kelp"), Kind.PLANT),
                Map.entry(block("vine"), Kind.PLANT),
                Map.entry(block("sugar_cane"), Kind.PLANT),
                Map.entry(block("water"), Kind.FLUID),
                Map.entry(block("lava"), Kind.FLUID),
                Map.entry(block("glowstone"), Kind.LIGHT),
                Map.entry(block("torch"), Kind.LIGHT),
                Map.entry(block("sea_lantern"), Kind.LIGHT),
                Map.entry(block("chest"), Kind.OTHER),
                Map.entry(block("lever"), Kind.OTHER),
                Map.entry(block("anvil"), Kind.OTHER));
        expected.forEach((block, kind) -> assertEquals(kind, Kind.of(block.defaultBlockState()), block.toString()));
        assertEquals(
                Kind.LIGHT,
                Kind.of(block("redstone_lamp").defaultBlockState().setValue(BlockStateProperties.LIT, true)));
        for (Block block : BuiltInRegistries.BLOCK) assertNotNull(Kind.of(block.defaultBlockState()), block.toString());
    }

    @Test
    void blocksThatWontStayAsBuiltAreMarked() {
        Map<Entry, Set<Quirk>> expected = new java.util.LinkedHashMap<>();
        for (String plain : List.of(
                "stone",
                "white_concrete",
                "oak_planks",
                "white_wool",
                "terracotta",
                "packed_ice",
                "blue_ice",
                "waxed_copper_block",
                "oxidized_copper",
                "dead_tube_coral_block",
                "coal_ore",
                "bookshelf",
                "netherrack",
                "dirt")) expected.put(entry(block(plain), "block/" + plain.replace("waxed_", "")), Set.of());
        for (String falls : List.of("sand", "gravel", "white_concrete_powder"))
            expected.put(entry(block(falls), "block/" + falls), Set.of(Quirk.FALLS));
        for (String changes :
                List.of("copper_block", "exposed_cut_copper", "tube_coral_block", "ice", "budding_amethyst"))
            expected.put(entry(block(changes), "block/" + changes), Set.of(Quirk.CHANGES));
        for (String reacts :
                List.of("redstone_block", "note_block", "slime_block", "redstone_ore", "redstone_lamp", "spawner"))
            expected.put(entry(block(reacts), "block/" + reacts), Set.of(Quirk.REACTS));
        expected.put(entry(block("infested_stone"), "block/stone"), Set.of(Quirk.REACTS));
        expected.put(entry(block("glass"), "block/glass"), Set.of());
        expected.put(entry(block("chain"), "block/chain"), Set.of(Quirk.GAPS));
        expected.put(
                entry(
                        block("sandstone"),
                        "block/sandstone_bottom",
                        "block/sandstone_top",
                        "block/sandstone",
                        "block/sandstone",
                        "block/sandstone",
                        "block/sandstone"),
                Set.of());
        expected.put(
                entry(
                        block("oak_log"),
                        "block/oak_log_top",
                        "block/oak_log_top",
                        "block/oak_log",
                        "block/oak_log",
                        "block/oak_log",
                        "block/oak_log"),
                Set.of(Quirk.MIXED));
        expected.put(
                entry(
                        block("grass_block"),
                        "block/dirt",
                        "block/grass_block_top",
                        "block/grass_block_side",
                        "block/grass_block_side",
                        "block/grass_block_side",
                        "block/grass_block_side"),
                Set.of(Quirk.CHANGES, Quirk.MIXED));
        expected.put(
                entry(
                        block("oak_door"),
                        "block/oak_log_top",
                        "block/oak_log_top",
                        "block/oak_log",
                        "block/oak_log",
                        "block/oak_log",
                        "block/oak_log"),
                Set.of());
        expected.forEach((entry, quirks) -> assertEquals(quirks, entry.quirks(), entry.toString()));
    }

    @Test
    void theUsualFiltersLeaveSomeBlockOfEveryKind() {
        Set<Kind> left = EnumSet.noneOf(Kind.class);
        for (Block block : BuiltInRegistries.BLOCK)
            if (Collections.disjoint(Quirk.ofState(block.defaultBlockState()), MatchFilters.fromSettings().quirksOut))
                left.add(Kind.of(block.defaultBlockState()));
        assertEquals(EnumSet.complementOf(EnumSet.of(Kind.SHELF)), left, "1.21.1 has no shelves");
    }

    @Test
    void blocksThatLookTheSameShareOneResult() {
        Entry stone = entry(block("stone"), "block/stone"),
                infested = entry(block("infested_stone"), "block/stone"),
                slab = entry(block("stone_slab"), "block/stone");
        Entry copper = entry(block("copper_block"), "block/copper_block"),
                waxed = entry(block("waxed_copper_block"), "block/copper_block");
        Entry andesite = entry(block("andesite"), "block/andesite");
        BlockIndex index = index(List.of(
                List.of(infested), List.of(slab), List.of(stone), List.of(copper), List.of(waxed), List.of(andesite)));
        List<BlockIndex.Look> looks = index.looks(Target.of(stats("block/stone").mean(Scale.T1)), query());
        assertEquals(3, looks.size());
        assertEquals(
                List.of(stone, infested, slab),
                looks.getFirst().matches().stream().map(BlockIndex.Match::entry).toList(),
                "the plain full block leads");
        assertEquals(
                List.of(waxed, copper),
                looks.getLast().matches().stream().map(BlockIndex.Match::entry).toList(),
                "waxed copper keeps its colour");
        assertEquals(
                1,
                index.looks(Target.of(stats("block/stone").mean(Scale.T1)), query().limit(1))
                        .size(),
                "the limit counts looks");
        Query slabs = query();
        slabs.kinds.add(Kind.SLAB);
        assertEquals(
                slab,
                index.looks(Target.of(stats("block/stone").mean(Scale.T1)), slabs)
                        .getFirst()
                        .first()
                        .entry());
    }

    @Test
    void aQueryLeavesMarkedBlocksOut() {
        Entry sand = entry(block("sand"), "block/sand"), stone = entry(block("stone"), "block/stone");
        BlockIndex index = index(List.of(List.of(sand), List.of(stone)));
        Query q = query();
        assertEquals(2, index.passing(q, Face.UP).size());
        q.quirksExcluded.add(Quirk.FALLS);
        assertEquals(List.of(stone), index.passing(q, Face.UP));
    }

    @Test
    void creativeOnlyBlocksAreTagged() {
        for (Block block : List.of(
                block("bedrock"),
                block("reinforced_deepslate"),
                block("end_portal_frame"),
                block("end_portal"),
                block("end_gateway"),
                block("spawner"),
                block("trial_spawner"),
                block("vault"),
                block("petrified_oak_slab"),
                block("infested_stone"),
                block("infested_deepslate"),
                block("command_block"),
                block("chain_command_block"),
                block("repeating_command_block"),
                block("jigsaw"),
                block("structure_block"),
                block("structure_void"),
                block("barrier"),
                block("light"),
                block("budding_amethyst"),
                block("chorus_plant"),
                block("frosted_ice"),
                block("bubble_column"),
                block("moving_piston"),
                block("piston_head"),
                block("nether_portal"),
                block("farmland"),
                block("dirt_path"),
                block("suspicious_sand"),
                block("suspicious_gravel"))) {
            assertTrue(CreativeOnly.is(block), block.toString());
        }
        for (Block block : List.of(
                block("stone"),
                block("oak_slab"),
                block("obsidian"),
                block("amethyst_block"),
                block("chorus_flower"),
                block("ice"),
                block("piston"),
                block("dirt"),
                block("sand"),
                block("deepslate"),
                block("stone_bricks"),
                block("water"))) {
            assertFalse(CreativeOnly.is(block), block.toString());
        }
        long infested = BuiltInRegistries.BLOCK.stream()
                .filter(b -> BuiltInRegistries.BLOCK.getKey(b).getPath().startsWith("infested_"))
                .count();
        assertEquals(7, infested);
        BuiltInRegistries.BLOCK.stream()
                .filter(b -> BuiltInRegistries.BLOCK.getKey(b).getPath().startsWith("infested_"))
                .forEach(b -> assertTrue(CreativeOnly.is(b), b.toString()));
        assertTrue(entry(block("bedrock"), "block/bedrock").creativeOnly());
        assertFalse(entry(block("stone"), "block/stone").creativeOnly());
    }

    @Test
    void shapesOfOneMaterialShareABase() {
        Map<String, String> expected = Map.ofEntries(
                Map.entry("minecraft:oak_planks", "minecraft:oak"),
                Map.entry("minecraft:oak_slab", "minecraft:oak"),
                Map.entry("minecraft:oak_fence_gate", "minecraft:oak"),
                Map.entry("minecraft:oak_wall_hanging_sign", "minecraft:oak"),
                Map.entry("minecraft:stripped_oak_log", "minecraft:oak"),
                Map.entry("minecraft:oak_pressure_plate", "minecraft:oak"),
                Map.entry("minecraft:crimson_stem", "minecraft:crimson"),
                Map.entry("minecraft:dark_oak_door", "minecraft:dark_oak"),
                Map.entry("minecraft:stone_bricks", "minecraft:stone_brick"),
                Map.entry("minecraft:stone_brick_stairs", "minecraft:stone_brick"),
                Map.entry("minecraft:mossy_stone_brick_wall", "minecraft:mossy_stone_brick"),
                Map.entry("minecraft:cobblestone", "minecraft:cobblestone"),
                Map.entry("minecraft:cobblestone_wall", "minecraft:cobblestone"),
                Map.entry("minecraft:bricks", "minecraft:brick"),
                Map.entry("minecraft:brick_slab", "minecraft:brick"),
                Map.entry("minecraft:red_nether_bricks", "minecraft:red_nether_brick"),
                Map.entry("minecraft:nether_brick_fence", "minecraft:nether_brick"),
                Map.entry("minecraft:quartz_block", "minecraft:quartz"),
                Map.entry("minecraft:quartz_stairs", "minecraft:quartz"),
                Map.entry("minecraft:smooth_quartz_slab", "minecraft:smooth_quartz"),
                Map.entry("minecraft:purpur_block", "minecraft:purpur"),
                Map.entry("minecraft:purpur_slab", "minecraft:purpur"),
                Map.entry("minecraft:prismarine_bricks", "minecraft:prismarine_brick"),
                Map.entry("minecraft:dark_prismarine_stairs", "minecraft:dark_prismarine"),
                Map.entry("minecraft:red_sandstone_wall", "minecraft:red_sandstone"),
                Map.entry("minecraft:end_stone_bricks", "minecraft:end_stone_brick"),
                Map.entry("minecraft:polished_blackstone_button", "minecraft:polished_blackstone"),
                Map.entry("minecraft:deepslate_tiles", "minecraft:deepslate_tile"),
                Map.entry("minecraft:deepslate_tile_wall", "minecraft:deepslate_tile"),
                Map.entry("minecraft:tuff_brick_slab", "minecraft:tuff_brick"),
                Map.entry("minecraft:waxed_cut_copper_stairs", "minecraft:waxed_cut_copper"),
                Map.entry("minecraft:copper_block", "minecraft:copper"),
                Map.entry("minecraft:copper_trapdoor", "minecraft:copper"),
                Map.entry("minecraft:stone", "minecraft:stone"),
                Map.entry("minecraft:stone_slab", "minecraft:stone"),
                Map.entry("somemod:ruby_bricks", "somemod:ruby_brick"),
                Map.entry("somemod:ruby_brick_slab", "somemod:ruby_brick"),
                Map.entry("minecraft:slab", "minecraft:slab"));
        expected.forEach((id, base) -> assertEquals(base, MaterialSets.base(id), id));
        List<String> ids = BuiltInRegistries.BLOCK.keySet().stream()
                .map(ResourceLocation::toString)
                .toList();
        java.util.Set<String> bases = new java.util.HashSet<>();
        List<String> orphans = new ArrayList<>();
        for (String id : ids) {
            if (id.endsWith("_slab") || id.endsWith("_stairs") || id.endsWith("_wall")) orphans.add(id);
            else bases.add(MaterialSets.base(id));
        }
        orphans.removeIf(id -> bases.contains(MaterialSets.base(id)));
        assertEquals(List.of("minecraft:petrified_oak_slab"), orphans);
    }

    @Test
    void variantsShareAFamilyAndDifferentStonesDont() {
        for (String id : List.of(
                "minecraft:stone_bricks",
                "minecraft:cracked_stone_bricks",
                "minecraft:mossy_stone_brick_stairs",
                "minecraft:chiseled_stone_bricks",
                "minecraft:infested_stone_bricks")) {
            assertEquals("minecraft:stone_brick", MaterialSets.family(id), id);
        }
        assertEquals("minecraft:cobblestone", MaterialSets.family("minecraft:mossy_cobblestone_wall"));
        List<String> stones = List.of(
                "minecraft:cobblestone", "minecraft:andesite", "minecraft:polished_andesite", "minecraft:smooth_stone");
        assertEquals(
                stones.size(),
                stones.stream().map(MaterialSets::family).distinct().count());
    }

    @Test
    void aSetIsNamedAfterItsMaterial() {
        for (String id : List.of(
                "minecraft:cherry_planks",
                "minecraft:cherry_slab",
                "minecraft:stripped_cherry_log",
                "minecraft:cherry_wall_hanging_sign")) {
            assertEquals("Cherry", MaterialSets.name(id), id);
        }
        assertEquals("Stone brick", MaterialSets.name("minecraft:stone_brick_stairs"));
        assertEquals("Dark oak", MaterialSets.name("minecraft:dark_oak_door"));
        assertEquals("Quartz", MaterialSets.name("minecraft:quartz_block"));
        assertEquals("Ruby brick", MaterialSets.name("somemod:ruby_bricks"));
        BlockIndex index = index(List.of(
                List.of(entry(block("cherry_planks"), "block/cherry_planks")),
                List.of(entry(block("cherry_slab"), "block/cherry_planks"))));
        assertEquals(
                "Cherry",
                index.materialName(index.statesOf(block("cherry_slab")).getFirst()));
    }

    @Test
    void aSetListsFullBlocksThenShapes() {
        BlockIndex index = index(List.of(
                List.of(entry(block("oak_stairs"), "block/oak_planks")),
                List.of(entry(block("oak_fence"), "block/oak_planks")),
                List.of(entry(block("oak_planks"), "block/oak_planks")),
                List.of(entry(block("oak_slab"), "block/oak_planks")),
                List.of(entry(block("oak_log"), "block/oak_log")),
                List.of(entry(block("stone"), "block/stone")),
                List.of(entry(block("oak_wall_sign").defaultBlockState(), true, "block/oak_planks"))));
        Entry slab = index.statesOf(block("oak_slab")).getFirst();
        assertEquals(
                List.of(
                        "minecraft:oak_planks",
                        "minecraft:oak_log",
                        "minecraft:oak_slab",
                        "minecraft:oak_stairs",
                        "minecraft:oak_fence"),
                index.materialSet(slab).stream().map(Entry::id).toList());
        assertEquals(
                List.of("minecraft:stone"),
                index.materialSet(index.statesOf(block("stone")).getFirst()).stream()
                        .map(Entry::id)
                        .toList());
        assertEquals(java.util.Set.of("minecraft"), index.namespaces());
        assertEquals(6, index.entries().size(), "the technical wall sign is left out");
        ModSettings.technicalBlocks = true;
        try {
            assertEquals(7, index.entries().size());
            assertEquals(6, index.materialSet(slab).size());
        } finally {
            ModSettings.reset();
        }
    }

    @Test
    void closestFindsBlocksByColourAndKeepsToTheFilters() {
        BlockState lit = block("redstone_lamp").defaultBlockState().setValue(BlockStateProperties.LIT, true);
        BlockState logX = block("oak_log").defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
        BlockIndex index = index(List.of(
                List.of(entry(block("stone"), "block/stone")),
                List.of(entry(block("red_concrete"), "block/red_concrete")),
                List.of(entry(block("white_concrete"), "block/white_concrete")),
                List.of(entry(block("oak_planks"), "block/oak_planks")),
                List.of(entry(block("oak_slab"), "block/oak_planks")),
                List.of(entry(
                        block("bookshelf"),
                        "block/oak_planks",
                        "block/oak_planks",
                        "block/bookshelf",
                        "block/bookshelf",
                        "block/bookshelf",
                        "block/bookshelf")),
                List.of(
                        entry(
                                block("oak_log"),
                                "block/oak_log_top",
                                "block/oak_log_top",
                                "block/oak_log",
                                "block/oak_log",
                                "block/oak_log",
                                "block/oak_log"),
                        entry(
                                logX,
                                false,
                                "block/oak_log",
                                "block/oak_log",
                                "block/oak_log",
                                "block/oak_log",
                                "block/oak_log_top",
                                "block/oak_log_top")),
                List.of(
                        entry(block("redstone_lamp"), "block/redstone_lamp"),
                        entry(lit, false, "block/redstone_lamp_on")),
                List.of(entry(block("bedrock"), "block/bedrock")),
                List.of(entry(block("command_block").defaultBlockState(), true, "block/command_block_front"))));

        Color red = stats("block/red_concrete").mean(Scale.T1);
        List<BlockIndex.Match> matches = index.closest(Target.of(red), query());
        assertEquals("minecraft:red_concrete", matches.getFirst().entry().id());
        assertTrue(matches.getFirst().distance() < 0.01);
        assertEquals(9, matches.size(), "one row a block, and the technical command block is left out");
        for (int i = 1; i < matches.size(); i++)
            assertTrue(matches.get(i - 1).distance() <= matches.get(i).distance());
        assertEquals(3, index.closest(Target.of(red), query().limit(3)).size());

        Color litColour = stats("block/redstone_lamp_on").mean(Scale.T1);
        BlockIndex.Match lamp =
                index.closest(Target.of(litColour), query().scale(Scale.T1)).getFirst();
        assertEquals("minecraft:redstone_lamp", lamp.entry().id());
        assertEquals("lit=true", lamp.entry().properties());
        assertFalse(lamp.entry().isDefaultState());
        Query separately = query();
        separately.statesSeparately = true;
        assertEquals(11, index.closest(Target.of(litColour), separately).size());

        Target endGrain = Target.of(stats("block/oak_log_top").mean(Scale.T1));
        BlockIndex.Match log = index.closest(endGrain, query()).stream()
                .filter(m -> m.entry().block() == block("oak_log"))
                .findFirst()
                .orElseThrow();
        assertTrue(
                log.face() == Face.DOWN || log.face() == Face.UP || log.face() == Face.WEST || log.face() == Face.EAST);
        assertEquals(
                Face.UP,
                index.statesOf(block("oak_log"))
                        .getFirst()
                        .bestFace(endGrain, Scale.T16, Metric.OKLAB, TintContext.none()));
        BlockIndex.Match north = index.closest(endGrain, query().face(Face.NORTH)).stream()
                .filter(m -> m.entry().block() == block("oak_log"))
                .findFirst()
                .orElseThrow();
        assertEquals(Face.NORTH, north.face());
        assertTrue(north.distance() > log.distance());

        Entry shelf = index.statesOf(block("bookshelf")).getFirst();
        Target shelves = Target.of(shelf, Face.NORTH, TintContext.none());
        assertFalse(shelves.flat());
        for (Scale s : Scale.values()) {
            for (Metric m : Metric.values()) {
                BlockIndex.Match first =
                        index.closest(shelves, query().scale(s).metric(m)).getFirst();
                assertEquals(0, first.distance(), 1e-9, s + " " + m);
            }
        }
        assertEquals(shelf, index.closest(shelves, query()).getFirst().entry());

        Color planks = stats("block/oak_planks").mean(Scale.T1);
        BlockIndex.Match shaded = index.closest(
                        Target.of(Shading.apply(planks, Face.NORTH)),
                        query().shading(true).scale(Scale.T1))
                .getFirst();
        assertTrue(
                shaded.face() == Face.NORTH || shaded.face() == Face.SOUTH,
                shaded.face().toString());
        assertTrue(shaded.distance() < 0.01);
        assertEquals(
                Face.UP,
                index.closest(Target.of(planks), query().scale(Scale.T1))
                        .getFirst()
                        .face(),
                "unshaded, the top wins among equals");

        Target any = Target.of(Color.ofRgb(0x808080));
        Query q = query();
        q.kinds.add(Kind.SLAB);
        assertEquals(List.of("minecraft:oak_slab"), ids(index.closest(any, q)));
        q = query();
        q.technical = true;
        assertEquals(10, index.closest(any, q).size());
        q.creativeOnly = Query.Tri.ONLY;
        assertEquals(
                List.of("minecraft:bedrock", "minecraft:command_block"),
                ids(index.closest(any, q)).stream().sorted().toList());
        q.creativeOnly = Query.Tri.EXCLUDE;
        assertEquals(8, index.closest(any, q).size());
        q = query();
        q.lightSource = Query.Tri.ONLY;
        assertEquals(List.of("minecraft:redstone_lamp"), ids(index.closest(any, q)));
        assertEquals("lit=true", index.closest(any, q).getFirst().entry().properties());
        q = query();
        q.sameTexture = true;
        assertFalse(ids(index.closest(any, q)).contains("minecraft:bookshelf"));
        assertTrue(ids(index.closest(any, q)).contains("minecraft:stone"));
        q = query();
        q.fullCube = true;
        assertFalse(ids(index.closest(any, q)).contains("minecraft:oak_slab"));
        q = query();
        q.badges.add(Badge.FLAT);
        assertEquals(
                List.of("minecraft:red_concrete", "minecraft:white_concrete"),
                ids(index.closest(any, q)).stream().sorted().toList());
        q = query();
        q.badges.add(Badge.BUSY);
        assertEquals(
                Face.NORTH,
                index.closest(any, q).stream()
                        .filter(m -> m.entry().block() == block("bookshelf"))
                        .findFirst()
                        .orElseThrow()
                        .face(),
                "only the bookshelf's sides are busy");
        q = query();
        q.tone = Tone.NEUTRAL;
        assertTrue(ids(index.closest(any, q)).contains("minecraft:stone"));
        assertFalse(ids(index.closest(any, q)).contains("minecraft:red_concrete"));
        q = query();
        q.lightnessMin = 0.85;
        assertEquals(List.of("minecraft:white_concrete"), ids(index.closest(any, q)));
        q = query();
        q.chromaMin = 0.12;
        assertEquals(List.of("minecraft:red_concrete"), ids(index.closest(any, q)));
        q = query();
        q.namespacesExcluded.add("minecraft");
        assertTrue(index.closest(any, q).isEmpty());
        q = query();
        q.namespaces.add("minecraft");
        assertEquals(9, index.closest(any, q).size());
        q = query();
        q.tinted = Query.Tri.ONLY;
        assertTrue(index.closest(any, q).isEmpty());

        assertEquals(
                Optional.of(red),
                index.colourOf(block("red_concrete").defaultBlockState(), Face.UP, TintContext.none()));
        assertEquals(Optional.of(litColour), index.colourOf(lit, Face.NORTH, TintContext.none()));
        assertEquals(
                Optional.of(red),
                index.colourOf(block("red_concrete").defaultBlockState(), Face.ANY, TintContext.none()));
        assertEquals(
                Optional.empty(),
                index.colourOf(block("diamond_block").defaultBlockState(), Face.UP, TintContext.none()));

        assertEquals(
                Optional.of(red.rgb()),
                ChromaStudioApi.colourOf(block("red_concrete").defaultBlockState(), Direction.UP, null));
        assertEquals(
                Optional.of(red.rgb()),
                ChromaStudioApi.colourOf(block("red_concrete").defaultBlockState(), Direction.EAST, Biomes.PLAINS));
        assertEquals(
                Optional.of(stats("block/bookshelf").mean(Scale.T1).rgb()),
                ChromaStudioApi.colourOf(block("bookshelf").defaultBlockState(), Direction.WEST, null),
                "the game's directions and the index's faces are in the same order");
        assertEquals(Optional.of(litColour.rgb()), ChromaStudioApi.colourOf(lit, Direction.NORTH, null));
        assertEquals(
                Optional.empty(),
                ChromaStudioApi.colourOf(block("diamond_block").defaultBlockState(), Direction.UP, null));
        assertEquals(List.of(block("red_concrete").defaultBlockState()), ChromaStudioApi.closest(red.rgb(), 1));
        assertEquals(
                List.of(block("red_concrete").defaultBlockState()),
                ChromaStudioApi.closest(0xFF000000 | red.rgb(), 1),
                "alpha is ignored");
        assertEquals(
                lit,
                ChromaStudioApi.closest(litColour.rgb(), 60).stream()
                        .filter(s -> s.getBlock() == block("redstone_lamp"))
                        .findFirst()
                        .orElseThrow(),
                "a block answers with its closest state");
        assertEquals(
                9,
                ChromaStudioApi.closest(red.rgb(), 60).size(),
                "technical blocks follow the setting, which starts off");
        assertTrue(ChromaStudioApi.closest(red.rgb(), 0).isEmpty());
        try {
            ModSettings.statesSeparately = true;
            assertEquals(
                    9,
                    ChromaStudioApi.closest(red.rgb(), 60).size(),
                    "still one state a block when the player lists states separately");
        } finally {
            ModSettings.reset();
        }
    }

    @Test
    void theApisMatcherChoosesAmongTheBlocksGivenOnTheFaceGiven() {
        BlockState logX = block("oak_log").defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
        index(List.of(
                List.of(entry(block("stone"), "block/stone")),
                List.of(entry(block("red_concrete"), "block/red_concrete")),
                List.of(entry(block("white_concrete"), "block/white_concrete")),
                List.of(
                        entry(
                                block("oak_log"),
                                "block/oak_log_top",
                                "block/oak_log_top",
                                "block/oak_log",
                                "block/oak_log",
                                "block/oak_log",
                                "block/oak_log"),
                        entry(
                                logX,
                                false,
                                "block/oak_log",
                                "block/oak_log",
                                "block/oak_log",
                                "block/oak_log",
                                "block/oak_log_top",
                                "block/oak_log_top"))));
        BlockState red = block("red_concrete").defaultBlockState(),
                white = block("white_concrete").defaultBlockState(),
                stone = block("stone").defaultBlockState(),
                logY = block("oak_log").defaultBlockState(),
                diamond = block("diamond_block").defaultBlockState();
        int redRgb = stats("block/red_concrete").mean(Scale.T1).rgb();

        BlockMatcher m = ChromaStudioApi.matcher(List.of(white, stone, diamond, white, red), Direction.UP, null);
        assertEquals(List.of(white, stone, red), m.blocks(), "in order, each once, and only what the index knows");
        assertEquals(red, m.closest(redRgb));
        assertEquals(red, m.closest(0xFF000000 | redRgb), "alpha is ignored");
        assertEquals(white, m.closest(0xFFFFFF));
        assertTrue(m.distance(redRgb, red) < 0.01);
        assertTrue(m.distance(redRgb, white) > m.distance(redRgb, red));
        assertTrue(Double.isNaN(m.distance(redRgb, diamond)));
        assertEquals(ChromaStudioApi.indexVersion(), m.indexVersion());
        assertTrue(ChromaStudioApi.indexReady());

        int endGrain = stats("block/oak_log_top").mean(Scale.T1).rgb();
        assertEquals(
                logY,
                ChromaStudioApi.matcher(List.of(logX, logY), Direction.UP, null).closest(endGrain));
        assertEquals(
                logX,
                ChromaStudioApi.matcher(List.of(logY, logX), Direction.WEST, null)
                        .closest(endGrain));
        int bark = stats("block/oak_log").mean(Scale.T1).rgb();
        assertEquals(
                logX,
                ChromaStudioApi.matcher(List.of(logY, logX), Direction.UP, null).closest(bark));

        Query q = query().scale(Scale.T8).face(Face.UP);
        q.kinds.clear();
        java.util.Random r = new java.util.Random(3);
        for (int i = 0; i < 200; i++) {
            int rgb = r.nextInt(0x1000000);
            BlockState own = BlockIndex.get().closest(Target.of(Color.ofRgb(rgb)), q).stream()
                    .map(x -> x.entry().state())
                    .filter(s -> s == white || s == stone || s == red)
                    .findFirst()
                    .orElseThrow();
            assertEquals(own, m.closest(rgb), Integer.toHexString(rgb));
        }

        List<Integer> colours = r.ints(5000, 0, 0x1000000).boxed().toList();
        List<BlockState> alone = colours.stream().map(m::closest).toList();
        assertEquals(alone, colours.parallelStream().map(m::closest).toList());

        BlockMatcher none = ChromaStudioApi.matcher(List.of(diamond), Direction.NORTH, null);
        assertTrue(none.isEmpty());
        assertNull(none.closest(redRgb));
    }

    @Test
    void blocksABlockEntityDrawsAreLeftOutUnlessAskedFor() {
        BlockState chest = block("chest").defaultBlockState();
        FaceLayers[] faces = new FaceLayers[6];
        Arrays.fill(
                faces,
                new FaceLayers(List.of(
                        new FaceLayers.Layer("minecraft:block/oak_planks", sampled("block/oak_planks"), -1, null, 1))));
        Entry drawn = new Entry(chest, "minecraft:chest", "", false, true, false, faces);
        assertTrue(drawn.blockEntityRendered() && !drawn.modelDraws());
        Entry barrier =
                new Entry(block("barrier").defaultBlockState(), "minecraft:barrier", "", true, true, false, faces);
        assertFalse(barrier.blockEntityRendered(), "nothing draws a barrier, so it isn't a block entity's");
        assertFalse(barrier.modelDraws());
        assertFalse(
                new Entry(block("furnace").defaultBlockState(), "minecraft:furnace", "", false, true, true, faces)
                        .blockEntityRendered(),
                "a furnace has a block entity and a model of its own");
        FaceLayers[] posts = new FaceLayers[6];
        Arrays.fill(
                posts,
                new FaceLayers(
                        List.of(new FaceLayers.Layer("minecraft:block/stone", sampled("block/stone"), -1, null, 1))));
        Entry bell = new Entry(block("bell").defaultBlockState(), "minecraft:bell", "", false, true, true, posts);
        assertTrue(bell.blockEntityRendered() && bell.modelDraws());
        BlockIndex index =
                index(List.of(List.of(entry(block("oak_planks"), "block/oak_planks")), List.of(drawn), List.of(bell)));
        assertFalse(index.statesOf(block("oak_planks")).getFirst().blockEntityRendered());
        assertEquals(
                List.of("minecraft:oak_planks"),
                ids(index.closest(Target.of(stats("block/stone").mean(Scale.T1)), query())),
                "a bell isn't grey");

        Target planks = Target.of(stats("block/oak_planks").mean(Scale.T1));
        assertEquals(List.of("minecraft:oak_planks"), ids(index.closest(planks, query())));
        Query q = query();
        q.blockEntityRendered = true;
        assertEquals(
                List.of("minecraft:chest", "minecraft:oak_planks", "minecraft:bell"), ids(index.closest(planks, q)));
        assertEquals(drawn, index.entryOf(chest));
        assertTrue(DebugCommand.describe(drawn, TintContext.none()).getFirst().contains("drawn by a block entity"));
    }

    private static List<String> gradient(BlockIndex index, MatchFilters filters, int steps, Color... stops) {
        List<Gradient.Candidate> candidates = new ArrayList<>();
        for (Entry e : filters.candidates(index, Face.UP, Scale.T16, TintContext.none())) {
            TextureStats look = e.face(Face.UP, TintContext.none());
            candidates.add(new Gradient.Candidate(e.id(), look.distribution(Scale.T16), look.spread()));
        }
        List<Oklch> ideal =
                Ramp.of(Arrays.stream(stops).map(Color::oklch).toList(), steps, Easing.LINEAR, HueArc.SHORTEST);
        return Gradient.solve(ideal, candidates, Metric.OKLAB, GradientFit.CLOSEST).steps().stream()
                .map(c -> (String) c.key())
                .toList();
    }

    @Test
    void aGradientOnlyChoosesBlocksTheMatchFiltersLetThrough() {
        FaceLayers[] planks = new FaceLayers[6];
        Arrays.fill(
                planks,
                new FaceLayers(List.of(
                        new FaceLayers.Layer("minecraft:block/oak_planks", sampled("block/oak_planks"), -1, null, 1))));
        Entry chest = new Entry(block("chest").defaultBlockState(), "minecraft:chest", "", false, true, false, planks);
        Entry barrier =
                new Entry(block("barrier").defaultBlockState(), "minecraft:barrier", "", true, true, false, planks);
        BlockState logX = block("oak_log").defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
        BlockIndex index = index(List.of(
                List.of(entry(block("spawner"), "block/spawner")),
                List.of(entry(block("bedrock"), "block/bedrock")),
                List.of(entry(block("black_concrete"), "block/black_concrete")),
                List.of(entry(block("gray_concrete"), "block/gray_concrete")),
                List.of(entry(block("deepslate_tiles"), "block/deepslate_tiles")),
                List.of(entry(block("polished_blackstone"), "block/polished_blackstone")),
                List.of(entry(block("stone"), "block/stone")),
                List.of(entry(block("white_concrete"), "block/white_concrete")),
                List.of(entry(block("oak_slab"), "block/oak_planks")),
                List.of(
                        entry(
                                block("oak_log"),
                                "block/oak_log_top",
                                "block/oak_log_top",
                                "block/oak_log",
                                "block/oak_log",
                                "block/oak_log",
                                "block/oak_log"),
                        entry(
                                logX,
                                false,
                                "block/oak_log",
                                "block/oak_log",
                                "block/oak_log",
                                "block/oak_log",
                                "block/oak_log_top",
                                "block/oak_log_top")),
                List.of(entry(block("command_block").defaultBlockState(), true, "block/command_block_front")),
                List.of(chest),
                List.of(barrier)));
        Color black = stats("block/black_concrete").mean(Scale.T16),
                spawner = stats("block/spawner").mean(Scale.T16),
                stone = stats("block/stone").mean(Scale.T16);

        MatchFilters filters = new MatchFilters();
        assertTrue(
                gradient(index, filters, 5, black, spawner, stone).contains("minecraft:spawner"),
                "with no filter a spawner is one of five dark greys");
        filters.creativeOnly = Query.Tri.EXCLUDE;
        for (int steps = 2; steps <= 5; steps++) {
            List<String> chosen = gradient(index, filters, steps, black, spawner, stone);
            assertEquals(steps, chosen.size());
            assertFalse(
                    chosen.contains("minecraft:spawner") || chosen.contains("minecraft:bedrock"),
                    chosen + " keeps to survival blocks");
        }

        Function<MatchFilters, List<String>> pool =
                f -> f.candidates(index, Face.UP, Scale.T16, TintContext.none()).stream()
                        .map(Entry::id)
                        .toList();
        List<String> open = pool.apply(new MatchFilters());
        assertEquals(10, open.size(), open + " has each drawn block once, and no technical one, chest or barrier");
        assertEquals(
                List.of(
                        "minecraft:bedrock",
                        "minecraft:black_concrete",
                        "minecraft:gray_concrete",
                        "minecraft:deepslate_tiles",
                        "minecraft:polished_blackstone",
                        "minecraft:stone",
                        "minecraft:white_concrete",
                        "minecraft:oak_log"),
                pool.apply(MatchFilters.fromSettings()),
                "the usual filters let full blocks through");
        for (MatchFilters each : List.of(new MatchFilters(), MatchFilters.fromSettings())) {
            Query match = new Query().scale(Scale.T16).tint(TintContext.none());
            each.apply(match);
            assertEquals(
                    index.passing(match, Face.UP).stream().map(Entry::id).toList(),
                    pool.apply(each),
                    "a gradient chooses from what Match lists");
        }
        assertFalse(open.contains("minecraft:chest")
                || open.contains("minecraft:barrier")
                || open.contains("minecraft:command_block"));
        MatchFilters f = new MatchFilters();
        f.kind = Kind.SLAB;
        assertEquals(List.of("minecraft:oak_slab"), pool.apply(f));
        f = new MatchFilters();
        f.fullCube = true;
        assertFalse(pool.apply(f).contains("minecraft:oak_slab"));
        f = new MatchFilters();
        f.lightnessMax = 0.3;
        assertEquals(List.of("minecraft:black_concrete"), pool.apply(f), "by the face a gradient reads");
        f = new MatchFilters();
        f.badges.add(Badge.FLAT);
        assertTrue(pool.apply(f).contains("minecraft:white_concrete")
                && !pool.apply(f).contains("minecraft:stone"));
        f = new MatchFilters();
        f.tone = Tone.WARM;
        assertEquals(List.of("minecraft:oak_slab", "minecraft:oak_log"), pool.apply(f));
        f = new MatchFilters();
        f.namespaces.put("minecraft", Query.Tri.EXCLUDE);
        assertEquals(List.of(), pool.apply(f));
        f = new MatchFilters();
        f.technical = true;
        assertTrue(pool.apply(f).contains("minecraft:command_block"));
        assertFalse(
                pool.apply(f).contains("minecraft:barrier"),
                "a barrier's model draws nothing, so it has no colour to give");
        f = new MatchFilters();
        f.blockEntityRendered = true;
        assertTrue(
                pool.apply(f).contains("minecraft:chest"), "chests come in with the filter that lists them in Match");
    }

    @Test
    void aQueryCanChooseAmongTheSidesAndAStateFindsItsEntry() {
        Entry twoTone = entry(
                block("oak_log"),
                "block/red_concrete",
                "block/red_concrete",
                "block/white_concrete",
                "block/white_concrete",
                "block/white_concrete",
                "block/white_concrete");
        Entry lantern = entry(block("lantern"), "block/stone");
        int before = BlockIndex.get().version();
        BlockIndex index = index(List.of(List.of(twoTone), List.of(lantern)));
        assertNotEquals(before, index.version(), "a build is a new version");

        Target red = Target.of(stats("block/red_concrete").mean(Scale.T1));
        Query q = query();
        assertEquals(Face.UP, index.closest(red, q).getFirst().face(), "any face finds the red top");
        q.faces.addAll(List.of(Face.NORTH, Face.SOUTH, Face.WEST, Face.EAST));
        BlockIndex.Match side = index.closest(red, q).stream()
                .filter(m -> m.entry() == twoTone)
                .findFirst()
                .orElseThrow();
        assertEquals(Face.NORTH, side.face(), "among the sides only, the first side is the best there is");
        assertTrue(side.distance() > 0.1, "and it is far from red");
        q.face(Face.DOWN);
        assertEquals(Face.DOWN, index.closest(red, q).getFirst().face(), "one named face overrides the choice");

        BlockState log = block("oak_log").defaultBlockState();
        assertSame(twoTone, index.entryOf(log));
        assertSame(
                twoTone,
                index.entryOf(log.setValue(BlockStateProperties.AXIS, Direction.Axis.X)),
                "a state the build left out answers as the block's first entry");
        assertSame(
                lantern,
                index.entryOf(block("lantern").defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true)),
                "a waterlogged state answers as the dry one");
        assertNull(index.entryOf(block("diamond_block").defaultBlockState()));

        assertSame(TintContext.none(), TintContext.at(BlockPos.ZERO));
    }

    private static Entry tinted(Block block, String sprite) {
        BlockState state = block.defaultBlockState();
        TintSource source = TintSource.of(BlockColors.createDefault(), 0);
        FaceLayers layers = new FaceLayers(
                List.of(new FaceLayers.Layer("minecraft:" + sprite, new Sampled(frame(sprite)), 0, source, 1)));
        return new Entry(state, BuiltInRegistries.BLOCK.getKey(block).toString(), "", false, true, new FaceLayers[] {
            layers, layers, layers, layers, layers, layers
        });
    }

    @Test
    void aBlockTargetKeepsItsStateAndFollowsTheBiomeAndTheIndex() {
        try {
            ModSettings.biomeMode = BiomeMode.CHOSEN;
            ModSettings.biome = "minecraft:plains";
            Entry grass = tinted(block("grass_block"), "block/grass_block_top");
            index(List.of(List.of(grass)));
            MatchState.follow();
            MatchState.setEntry(grass, Face.UP, null);
            Color plains = MatchState.colour();
            assertEquals(MatchState.target().colour(), plains);
            ModSettings.biome = "minecraft:badlands";
            MatchState.changed();
            assertNotEquals(plains, MatchState.colour(), "the swatch follows the biome control");
            assertEquals(MatchState.target().colour(), MatchState.colour(), "and is the colour that is searched for");

            MatchState.follow();
            int before = MatchState.revision();
            Color badlands = MatchState.colour();
            assertTrue(ModSettings.set("biome", "minecraft:plains"));
            MatchState.follow();
            assertEquals(plains, MatchState.colour(), "a biome set in the settings screen is followed too");
            assertEquals(MatchState.target().colour(), MatchState.colour());
            assertNotEquals(before, MatchState.revision(), "and the tabs search again");
            ModSettings.reset("biome");
            ModSettings.biomeMode = BiomeMode.CHOSEN;
            ModSettings.biome = "minecraft:badlands";
            MatchState.follow();
            assertEquals(badlands, MatchState.colour());
            int settled = MatchState.revision();
            MatchState.follow();
            assertEquals(settled, MatchState.revision(), "with nothing changed there is nothing to tell");

            Entry dust = tinted(block("redstone_wire"), "block/redstone_dust_dot");
            BlockState powered = dust.state().setValue(BlockStateProperties.POWER, 15);
            Map<BlockState, Entry> byState = new IdentityHashMap<>();
            byState.put(dust.state(), dust);
            byState.put(powered, dust);
            BlockIndex.get().adopt(List.of(List.of(dust)), byState);
            BlockIndex index = BlockIndex.get();
            TintContext here = TintContext.biome(Biomes.PLAINS);
            Color seen = index.colourOf(powered, Face.UP, here).orElseThrow();
            MatchState.setEntry(index.entryOf(powered), powered, Face.UP, here);
            assertEquals(seen, MatchState.colour(), "the target is the dust as it was powered");
            assertEquals(seen, MatchState.target().colour());
            assertNotEquals(seen, Target.of(dust, Face.UP, here).colour(), "which unpowered dust is not");
            assertEquals("power=15", MatchState.entryProperties());
            assertEquals("", Entry.properties(dust.state()));

            Entry old = entry(block("stone"), "block/red_concrete");
            index(List.of(List.of(old)));
            MatchState.follow();
            MatchState.setEntry(old, Face.UP, null);
            int revision = MatchState.revision();
            Entry after = entry(block("stone"), "block/blue_concrete");
            index(List.of(List.of(after)));
            MatchState.follow();
            assertSame(after, MatchState.entry());
            assertEquals(stats("block/blue_concrete").mean(Scale.T1), MatchState.colour());
            assertEquals(MatchState.colour(), MatchState.target().colour());
            assertNotEquals(revision, MatchState.revision(), "the tabs are told to search again");
            MatchState.follow();
            assertSame(after, MatchState.entry(), "with no new build there is nothing to follow");
        } finally {
            ModSettings.reset();
            MatchState.setColour(Color.ofRgb(0x808080));
        }
    }

    private static List<String> ids(List<BlockIndex.Match> matches) {
        return matches.stream().map(m -> m.entry().id()).toList();
    }

    @Test
    @EnabledIfSystemProperty(named = "chroma.timing", matches = "true")
    void aFlatTargetAnswersWithinAFrameOrTwo() {
        List<List<Entry>> blocks = new ArrayList<>();
        List<ResourceLocation> textures = new ArrayList<>(resources
                .listResources("textures/block", id -> id.getPath().endsWith(".png"))
                .keySet());
        List<Block> all = BuiltInRegistries.BLOCK.stream()
                .filter(b -> !b.defaultBlockState().isAir())
                .toList();
        for (int i = 0; i < all.size(); i++) {
            List<Entry> states = new ArrayList<>();
            for (int s = 0; s < 2; s++) {
                String[] sprites = new String[6];
                for (int f = 0; f < 6; f++) {
                    String path =
                            textures.get((i * 13 + s * 7 + f) % textures.size()).getPath();
                    sprites[f] = path.substring("textures/".length(), path.length() - ".png".length());
                }
                states.add(entry(all.get(i).defaultBlockState(), false, sprites));
            }
            blocks.add(states);
        }
        BlockIndex index = index(blocks);
        Target target = Target.of(Color.ofRgb(0x3A7D44));
        for (Metric metric : Metric.values()) {
            for (boolean shading : new boolean[] {false, true}) {
                Query q = query().metric(metric).shading(shading);
                for (int warm = 0; warm < 5; warm++) index.closest(target, q);
                long start = System.nanoTime();
                int runs = 20;
                for (int i = 0; i < runs; i++) index.closest(target, q);
                double ms = (System.nanoTime() - start) / 1e6 / runs;
                System.out.printf("closest: %d blocks, %s, shading %s: %.2f ms%n", blocks.size(), metric, shading, ms);
                assertTrue(ms < 100, metric + " took " + ms + " ms");
            }
        }
        List<BlockState> allowed =
                all.subList(0, 400).stream().map(Block::defaultBlockState).toList();
        BlockMatcher matcher = ChromaStudioApi.matcher(allowed, Direction.NORTH, null);
        int[] colours = new java.util.Random(5).ints(30_000, 0, 0x1000000).toArray();
        for (int c : colours) matcher.closest(c ^ 0x010101);
        long start = System.nanoTime();
        for (int c : colours) matcher.closest(c);
        double ms = (System.nanoTime() - start) / 1e6;
        System.out.printf(
                "matcher: %d blocks, %d new colours: %.1f ms%n",
                matcher.blocks().size(), colours.length, ms);
        assertTrue(ms < 500, "the matcher took " + ms + " ms");
    }
}
