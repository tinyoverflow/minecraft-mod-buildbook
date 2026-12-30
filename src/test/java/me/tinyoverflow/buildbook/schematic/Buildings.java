package me.tinyoverflow.buildbook.schematic;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** For tests of other packages. */
public final class Buildings {
    private Buildings() {}

    public static Schematic of(int width, int height, int depth, Map<BlockPos, BlockState> blocks) {
        var schematic = new Schematic(width, height, depth);
        blocks.forEach((pos, state) -> schematic.set(pos.getX(), pos.getY(), pos.getZ(), state));
        return schematic;
    }
}
