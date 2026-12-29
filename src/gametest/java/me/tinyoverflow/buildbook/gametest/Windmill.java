package me.tinyoverflow.buildbook.gametest;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** The building in the trailer and in the pictures. It is our own, so everybody can see it. The middle is at 0/0, and the sails look to the south. */
final class Windmill {
    static final int HUB = 10;
    /** The layer of the sails and of the steps. */
    static final int FRONT = 5;
    /** How far the cut corners are from the middle, for each radius. */
    private static final int[] CUTS = {0, 1, 3, 4, 6, 7};

    private final Map<BlockPos, BlockState> all = new LinkedHashMap<>();

    private Windmill() {}

    static Map<BlockPos, BlockState> blocks() {
        var mill = new Windmill();
        mill.tower();
        mill.roof();
        mill.sails();
        return mill.all;
    }

    /** As somebody would build it: from the bottom to the top, and the sails at the end. */
    static List<BlockPos> order(Map<BlockPos, BlockState> all) {
        return all.keySet().stream().sorted(Comparator.comparingInt((BlockPos it) -> it.getZ() == FRONT && it.getY() > 0 && !(it.getY() < 6 && Math.abs(it.getX()) < 3) ? 40 + it.getY() : it.getY())
            .thenComparingDouble(it -> Math.atan2(it.getX(), it.getZ()))).toList();
    }

    private static boolean inside(int x, int z, int radius) {
        return Math.abs(x) <= radius && Math.abs(z) <= radius && Math.abs(x) + Math.abs(z) <= CUTS[radius];
    }

    private static boolean edge(int x, int z, int radius) {
        return inside(x, z, radius) && !(inside(x + 1, z, radius) && inside(x - 1, z, radius) && inside(x, z + 1, radius) && inside(x, z - 1, radius));
    }

    private void put(int x, int y, int z, Block block) { put(x, y, z, block.defaultBlockState()); }
    private void put(int x, int y, int z, BlockState state) { all.put(new BlockPos(x, y, z), state); }

    private void ring(int y, int radius, Block wall, Block post) {
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            if (!edge(x, z, radius)) continue;
            boolean corner = Math.max(Math.abs(x), Math.abs(z)) == radius && Math.min(Math.abs(x), Math.abs(z)) == CUTS[radius] - radius;
            put(x, y, z, post != null && corner ? post : wall);
        }
    }

    private void tower() {
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) if (inside(x, z, 4)) put(x, 0, z, Blocks.STONE_BRICKS);
        ring(1, 4, Blocks.STONE_BRICKS, null);
        for (int y = 2; y < 4; y++) ring(y, 4, Blocks.CALCITE, Blocks.SPRUCE_LOG);
        // The gallery all around
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
            if (inside(x, z, 5)) put(x, 4, z, Blocks.SPRUCE_PLANKS);
            if (edge(x, z, 5)) put(x, 5, z, Blocks.SPRUCE_FENCE);
        }
        for (int y = 5; y < 12; y++) ring(y, 3, Blocks.CALCITE, Blocks.SPRUCE_LOG);
        for (int side : new int[] {-3, 3}) for (int y = 6; y < 8; y++) {
            put(0, y, side, Blocks.GLASS);
            put(side, y, 0, Blocks.GLASS);
        }
        for (int x : new int[] {-4, 4}) for (int y = 2; y < 4; y++) put(x, y, 0, Blocks.GLASS);
        var door = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
        put(0, 1, 4, door);
        put(0, 2, 4, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        for (int x = -1; x <= 1; x++) put(x, 0, FRONT, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
        for (int x : new int[] {-2, 2}) put(x, 3, FRONT, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    private void roof() {
        for (int i = 0; i < 4; i++) {
            int radius = 4 - i;
            for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
                if (!edge(x, z, radius)) continue;
                var facing = Math.abs(x) > Math.abs(z) ? x > 0 ? Direction.WEST : Direction.EAST : z > 0 ? Direction.NORTH : Direction.SOUTH;
                put(x, 11 + i, z, Blocks.MANGROVE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing));
            }
        }
        put(0, 14, 0, Blocks.MANGROVE_PLANKS);
        put(0, 15, 0, Blocks.MANGROVE_SLAB);
    }

    private void sails() {
        var axle = Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);
        put(0, HUB, 3, axle);
        put(0, HUB, 4, axle);
        put(0, HUB, FRONT, axle);
        for (int i = 1; i <= 5; i++) {
            arm(i, i, Blocks.SPRUCE_PLANKS);
            if (i < 2) continue;
            arm(i + 1, i, Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE));
            arm(i + 2, i, Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE));
        }
    }

    /** The same on all four arms. */
    private void arm(int x, int y, Block block) {
        for (int i = 0; i < 4; i++) {
            put(x, HUB + y, FRONT, block);
            int turned = -y;
            y = x;
            x = turned;
        }
    }
}
