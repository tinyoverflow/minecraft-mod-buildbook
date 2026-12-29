package me.tinyoverflow.buildbook.schematic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** No file says where the front of a building is. Most of the time, it is where the entrance leads outside. */
final class Front {
    /** For a door with nothing in front of it. Doors inside of a building count less, because there are walls on both sides. */
    private static final double FREE = 10;
    /** A gate can also belong to a garden behind the house. */
    private static final double GATE = .3;
    private static final double SIGN = 1;

    private Front() {}

    /** Null without anything that has a front. */
    static Direction of(Schematic schematic) {
        // By the number of the direction.
        double[] scores = new double[4];
        for (long section : schematic.getSections()) {
            int left = SectionPos.x(section) * 16;
            int bottom = SectionPos.y(section) * 16;
            int back = SectionPos.z(section) * 16;
            for (int y = bottom; y < bottom + 16; y++) for (int z = back; z < back + 16; z++) for (int x = left; x < left + 16; x++)
                add(scores, schematic, x, y, z, schematic.get(x, y, z));
        }
        Direction best = null;
        // The first one of several is always the same, so the picture does not change.
        for (var it : Direction.Plane.HORIZONTAL) if (scores[it.get2DDataValue()] > (best == null ? 0 : scores[best.get2DDataValue()])) best = it;
        return best;
    }

    private static void add(double[] scores, Schematic schematic, int x, int y, int z, BlockState state) {
        if (state.getBlock() instanceof WallSignBlock) {
            var facing = state.getValue(WallSignBlock.FACING);
            if (count(schematic, x, y, z, facing) == 0) scores[facing.get2DDataValue()] += SIGN;
            return;
        }
        boolean door = state.getBlock() instanceof DoorBlock;
        if (door ? state.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER : !(state.getBlock() instanceof FenceGateBlock)) return;
        double weight = door ? 1 : GATE;
        // The player looks in this direction when they place it, usually from the outside.
        var inside = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        var outside = inside.getOpposite();
        double more = FREE / (1 + count(schematic, x, y, z, outside)) - FREE / (1 + count(schematic, x, y, z, inside));
        scores[(more >= 0 ? outside : inside).get2DDataValue()] += weight * Math.abs(more);
        scores[outside.get2DDataValue()] += weight;
    }

    /** The blocks between a door and the edge of the building, as high as the player. */
    private static int count(Schematic schematic, int x, int y, int z, Direction way) {
        int blocks = 0;
        for (int i = 1; ; i++) {
            int nowX = x + way.getStepX() * i;
            int nowZ = z + way.getStepZ() * i;
            if (nowX < 0 || nowZ < 0 || nowX >= schematic.getWidth() || nowZ >= schematic.getDepth()) return blocks;
            for (int up = 0; up < 2; up++) if (!schematic.get(nowX, y + up, nowZ).getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()) blocks++;
        }
    }
}
