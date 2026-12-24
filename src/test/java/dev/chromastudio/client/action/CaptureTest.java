package dev.chromastudio.client.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import dev.chromastudio.client.index.TestIndex;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class CaptureTest {
    @BeforeAll
    static void loadGame() {
        TestIndex.loadGame();
        TestIndex.index(
                Map.of("oak_stairs", "block/oak_planks", "oak_log", "block/oak_log", "oak_door", "block/oak_planks"));
    }

    @Test
    void aBlockIsListedOnceHoweverItIsTurned() {
        BlockState stairs = TestIndex.block("oak_stairs").defaultBlockState();
        for (Direction way : Direction.Plane.HORIZONTAL)
            assertEquals(
                    "minecraft:oak_stairs",
                    Capture.listed(stairs.setValue(BlockStateProperties.HORIZONTAL_FACING, way))
                            .idWithProperties());
        assertEquals(
                "minecraft:oak_log",
                Capture.listed(TestIndex.block("oak_log")
                                .defaultBlockState()
                                .setValue(BlockStateProperties.AXIS, Direction.Axis.X))
                        .idWithProperties());
    }

    @Test
    void aBlockTwoPlacesLongCountsOnce() {
        BlockPos at = new BlockPos(3, 70, 5);
        BlockState door = TestIndex.block("oak_door").defaultBlockState(),
                top = door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
        assertSame(at, Capture.countedAt(door, at));
        assertEquals(at.below(), Capture.countedAt(top, at));
        assertEquals(
                "minecraft:oak_door",
                Capture.listed(top).idWithProperties(),
                "a top half captured alone is still a door");
        BlockState bed = TestIndex.block("red_bed")
                .defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        assertSame(at, Capture.countedAt(bed, at));
        assertEquals(at.west(), Capture.countedAt(bed.setValue(BlockStateProperties.BED_PART, BedPart.HEAD), at));
        assertSame(at, Capture.countedAt(TestIndex.block("stone").defaultBlockState(), at));
    }
}
