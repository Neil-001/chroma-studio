package dev.chromastudio.client.index;

import dev.chromastudio.core.color.Oklab;
import dev.chromastudio.core.color.Scale;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BuddingAmethystBlock;
import net.minecraft.world.level.block.CartographyTableBlock;
import net.minecraft.world.level.block.ChorusFlowerBlock;
import net.minecraft.world.level.block.CopperBulbBlock;
import net.minecraft.world.level.block.CoralBlock;
import net.minecraft.world.level.block.CrackingIceBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.InfestedBlock;
import net.minecraft.world.level.block.LoomBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.NyliumBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.RedStoneOreBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.ScaffoldingBlock;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SpongeBlock;
import net.minecraft.world.level.block.SpreadingSnowyBlock;
import net.minecraft.world.level.block.StonecutterBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;

public enum Quirk {
    FALLS,
    CHANGES,
    REACTS,
    GAPS,
    MIXED;

    static final double FILLED_FROM = 0.25;
    static final double SAME_UP_TO = 0.08;

    private static final Set<Kind> THIN = EnumSet.of(Kind.PANE, Kind.DOOR);
    private static final List<Class<?>> FALLING = List.of(Fallable.class, ScaffoldingBlock.class);
    private static final List<Class<?>> CHANGING = List.of(
            CoralBlock.class,
            IceBlock.class,
            CrackingIceBlock.class,
            SpreadingSnowyBlock.class,
            NyliumBlock.class,
            BuddingAmethystBlock.class,
            SnowLayerBlock.class,
            SpongeBlock.class,
            ChorusFlowerBlock.class,
            SaplingBlock.class,
            CropBlock.class);
    private static final List<Class<?>> REACTING = List.of(
            EntityBlock.class,
            PistonBaseBlock.class,
            RedstoneLampBlock.class,
            CopperBulbBlock.class,
            NoteBlock.class,
            TntBlock.class,
            BaseRailBlock.class,
            TripWireBlock.class,
            InfestedBlock.class,
            RespawnAnchorBlock.class,
            RedStoneOreBlock.class,
            SlimeBlock.class,
            HoneyBlock.class,
            PowderSnowBlock.class,
            AbstractCandleBlock.class,
            CraftingTableBlock.class,
            CartographyTableBlock.class,
            LoomBlock.class,
            GrindstoneBlock.class,
            StonecutterBlock.class);

    public static Set<Quirk> ofState(BlockState state) {
        Set<Quirk> found = EnumSet.noneOf(Quirk.class);
        Block block = state.getBlock();
        if (is(block, FALLING)) found.add(FALLS);
        if (is(block, CHANGING)
                || block instanceof WeatheringCopper copper
                        && copper.getAge() != WeatheringCopper.WeatherState.OXIDIZED) found.add(CHANGES);
        if (!(block instanceof ShelfBlock) && (is(block, REACTING) || signals(state))) found.add(REACTS);
        return found;
    }

    static Set<Quirk> of(BlockState state, FaceLayers[] faces) {
        Set<Quirk> found = ofState(state);
        double filled = 0;
        List<Oklab> means = new ArrayList<>();
        for (FaceLayers face : faces) {
            var stats = face.sample(state, TintContext.none()).stats;
            filled = Math.max(filled, stats.coverage());
            means.add(stats.mean(Scale.T1).oklab());
        }
        if (filled < FILLED_FROM) found.add(GAPS);
        if (!THIN.contains(Kind.of(state)))
            for (Oklab a : means) for (Oklab b : means) if (a.distance(b) > SAME_UP_TO) found.add(MIXED);
        return Collections.unmodifiableSet(found);
    }

    @SuppressWarnings("deprecation")
    private static boolean signals(BlockState state) {
        return state.isSignalSource();
    }

    private static boolean is(Block block, List<Class<?>> types) {
        for (Class<?> type : types) if (type.isInstance(block)) return true;
        return false;
    }
}
