package dev.chromastudio.client.export;

import dev.chromastudio.client.action.PaletteBlocks;
import dev.chromastudio.client.index.Kind;
import dev.chromastudio.client.index.MaterialSets;
import dev.chromastudio.client.index.Quirk;
import dev.chromastudio.core.color.Color;
import dev.chromastudio.core.export.House;
import dev.chromastudio.core.export.House.Cell;
import dev.chromastudio.core.export.House.Part;
import dev.chromastudio.core.export.House.Role;
import dev.chromastudio.core.palette.Palette;
import dev.chromastudio.core.palette.PaletteEntry;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import org.jetbrains.annotations.Nullable;

public final class HouseBuild {
    private static final double SAME_LOOK = 0.05;

    private record Shapes(
            PaletteEntry entry,
            @Nullable BlockState cube,
            @Nullable BlockState stairs,
            @Nullable BlockState slab,
            @Nullable BlockState pane,
            @Nullable BlockState door) {}

    private final Palette palette;
    private final List<Shapes> shapes = new ArrayList<>();
    private final List<Part> parts = new ArrayList<>();
    private final Map<Role, Integer> cast;
    private final int[] entries = new int[House.WIDTH * House.HEIGHT * House.DEPTH];
    private final BlockState[] cells = new BlockState[entries.length];

    public HouseBuild(Palette palette, long seed) {
        this.palette = palette;
        for (PaletteEntry e : palette.entries) {
            Shapes s = shapes(e);
            if (s == null) continue;
            shapes.add(s);
            BlockState look = s.cube != null ? s.cube : s.pane;
            Color colour = look == null ? null : PaletteBlocks.plainColour(entryOf(look));
            boolean wood = look != null && look.instrument() == NoteBlockInstrument.BASS;
            boolean unruly = s.cube == null
                    || Kind.of(s.cube) != Kind.FULL
                    || !Quirk.ofState(s.cube).isEmpty();
            parts.add(new Part(
                    colour == null ? null : colour.oklab(),
                    e.weight(),
                    s.cube != null,
                    s.stairs != null,
                    s.cube != null && s.cube.hasProperty(BlockStateProperties.AXIS),
                    wood,
                    unruly,
                    s.pane != null,
                    s.door != null));
        }
        Map<Role, Integer> chosen = new EnumMap<>(Role.class);
        for (Role role : Role.values()) {
            String id = palette.house.get(key(role));
            for (int i = 0; id != null && i < shapes.size(); i++)
                if (shapes.get(i).entry.idWithProperties().equals(id)) chosen.putIfAbsent(role, i);
        }
        cast = House.cast(parts, chosen, seed);
        Map<Role, List<Integer>> mixes = new EnumMap<>(Role.class);
        for (Role role : Role.values()) mixes.put(role, House.mix(parts, cast, role));
        for (int y = 0; y < House.HEIGHT; y++)
            for (int z = 0; z < House.DEPTH; z++)
                for (int x = 0; x < House.WIDTH; x++) {
                    int at = at(x, y, z);
                    entries[at] = -1;
                    Cell cell = House.at(x, y, z);
                    if (cell == null || cast.isEmpty()) continue;
                    List<Integer> mix = mixes.get(cell.role());
                    if (!mix.isEmpty())
                        entries[at] = cell.shape() == House.Shape.STEP
                                ? mix.getFirst()
                                : House.pick(parts, mix, seed, x, y, z);
                    cells[at] = state(cell, entries[at] < 0 ? null : shapes.get(entries[at]));
                }
    }

    private static int at(int x, int y, int z) {
        return (y * House.DEPTH + z) * House.WIDTH + x;
    }

    public static String key(Role role) {
        return role.name().toLowerCase(Locale.ROOT);
    }

    public boolean empty() {
        return !cast.containsKey(Role.WALL);
    }

    public BlockState[] cells() {
        return cells.clone();
    }

    public @Nullable BlockState facade(int x, int y) {
        for (int z = 0; z < House.DEPTH; z++) if (cells[at(x, y, z)] != null) return cells[at(x, y, z)];
        return null;
    }

    public @Nullable PaletteEntry cast(Role role) {
        return cast.containsKey(role) ? shapes.get(cast.get(role)).entry : null;
    }

    public @Nullable BlockState look(Role role) {
        if (!cast.containsKey(role)) return role == Role.WINDOW ? Blocks.GLASS.defaultBlockState() : null;
        Shapes s = shapes.get(cast.get(role));
        return switch (role) {
            case WALL, FRAME, ROOF, BASE -> s.cube;
            case WINDOW -> s.pane;
            case DOOR -> s.door;
        };
    }

    public boolean chosen(Role role) {
        PaletteEntry now = cast(role);
        return now != null && now.idWithProperties().equals(palette.house.get(key(role)));
    }

    public List<PaletteEntry> choices(Role role) {
        List<PaletteEntry> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < parts.size(); i++)
            if (parts.get(i).plays(role) && seen.add(shapes.get(i).entry.idWithProperties()))
                out.add(shapes.get(i).entry);
        return out;
    }

    public void step(Role role, int by) {
        List<PaletteEntry> choices = choices(role);
        if (choices.isEmpty()) return;
        int now = choices.indexOf(cast(role)), next = Math.floorMod(now + by, choices.size());
        palette.house.put(key(role), choices.get(now < 0 ? 0 : next).idWithProperties());
    }

    public List<String> unused() {
        Set<Integer> used = new HashSet<>(cast.values());
        for (int e : entries) if (e >= 0) used.add(e);
        List<String> out = new ArrayList<>();
        for (int i = 0; i < shapes.size(); i++)
            if (!used.contains(i)) out.add(shapes.get(i).entry.idWithProperties());
        return out;
    }

    private static PaletteEntry entryOf(BlockState state) {
        return new PaletteEntry(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), "");
    }

    private static @Nullable Shapes shapes(PaletteEntry e) {
        BlockState state = SchematicExporter.stateFor(e);
        if (state == null) return null;
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), base = MaterialSets.base(id);
        Kind kind = Kind.of(state);
        BlockState cube = kind == Kind.FULL || kind == Kind.LIGHT && Kind.fullCube(state) ? state : null;
        if (cube == null
                && kind != Kind.GLASS
                && kind != Kind.PANE
                && kind != Kind.LEAVES
                && kind != Kind.PLANT
                && kind != Kind.FLUID)
            cube = Stream.of("", "s", "_planks", "_block")
                    .map(suffix -> found(base + suffix))
                    .filter(s -> s != null && Kind.of(s) == Kind.FULL)
                    .findFirst()
                    .orElse(null);
        Color looks = cube == null ? null : PaletteBlocks.plainColour(cube == state ? e : entryOf(cube));
        BlockState pane = kind == Kind.PANE ? state : null;
        if (kind == Kind.GLASS) {
            pane = found(id + "_pane");
            if (pane == null || !(pane.getBlock() instanceof IronBarsBlock)) pane = state;
        }
        return new Shapes(
                e,
                cube,
                cube == null ? null : like(found(base + "_stairs"), StairBlock.class, looks),
                cube == null ? null : like(found(base + "_slab"), SlabBlock.class, looks),
                pane,
                like(
                        kind == Kind.DOOR ? state.getBlock().defaultBlockState() : found(base + "_door"),
                        DoorBlock.class,
                        null));
    }

    private static @Nullable BlockState found(String id) {
        ResourceLocation name = ResourceLocation.tryParse(id);
        return name == null
                ? null
                : BuiltInRegistries.BLOCK
                        .getOptional(name)
                        .map(Block::defaultBlockState)
                        .orElse(null);
    }

    private static @Nullable BlockState like(
            @Nullable BlockState state, Class<? extends Block> type, @Nullable Color looks) {
        if (state == null || !type.isInstance(state.getBlock())) return null;
        Color own = looks == null ? null : PaletteBlocks.plainColour(entryOf(state));
        return own == null || own.oklab().distance(looks.oklab()) <= SAME_LOOK ? state : null;
    }

    private static @Nullable BlockState state(Cell cell, @Nullable Shapes s) {
        if (s == null)
            return cell.role() == Role.WINDOW ? pane(Blocks.GLASS_PANE.defaultBlockState(), cell.shape()) : null;
        return switch (cell.shape()) {
            case CUBE -> s.cube;
            case POST -> turned(s.cube, Direction.Axis.Y);
            case BEAM -> turned(s.cube, Direction.Axis.X);
            case RAFTER -> turned(s.cube, Direction.Axis.Z);
            case FRONT_SLOPE ->
                s.stairs == null ? s.cube : s.stairs.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
            case BACK_SLOPE ->
                s.stairs == null ? s.cube : s.stairs.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
            case RIDGE -> s.slab == null ? s.cube : s.slab;
            case STEP ->
                s.stairs != null
                        ? s.stairs.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH)
                        : s.slab != null ? s.slab : s.cube;
            case PANE, SIDE_PANE -> pane(s.pane, cell.shape());
            case DOOR_BOTTOM ->
                s.door == null ? null : s.door.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
            case DOOR_TOP ->
                s.door == null
                        ? null
                        : s.door.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH)
                                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
        };
    }

    private static @Nullable BlockState pane(@Nullable BlockState pane, House.Shape shape) {
        if (pane == null || !(pane.getBlock() instanceof IronBarsBlock)) return pane;
        return shape == House.Shape.PANE
                ? pane.setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.WEST, true)
                : pane.setValue(BlockStateProperties.NORTH, true).setValue(BlockStateProperties.SOUTH, true);
    }

    private static BlockState turned(BlockState cube, Direction.Axis axis) {
        return cube.hasProperty(BlockStateProperties.AXIS) ? cube.setValue(BlockStateProperties.AXIS, axis) : cube;
    }
}
