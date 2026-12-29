package me.tinyoverflow.buildbook.preview;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BeaconBeamBlock;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Vector4f;

/** What is between the eyes and the middle of a block. One can look through glass, ice and water. */
final class Sight {
    /** How much of the color of the glass is on what is behind it. */
    private static final float STRENGTH = .4f;

    private final ClientLevel level;
    private final Vector4f tint = new Vector4f(1);
    private boolean covered;
    private BlockState last;

    private Sight(ClientLevel level) { this.level = level; }

    static Sight of(ClientLevel level, Vec3 eye, BlockPos goal) {
        var sight = new Sight(level);
        var to = Vec3.atCenterOf(goal);
        BlockGetter.traverseBlocks(eye, to, sight, (it, pos) -> pos.equals(goal) || it.pass(eye, to, pos) ? true : null, it -> false);
        return sight;
    }

    /** Whether there is something that nobody can look through. */
    boolean isCovered() { return covered; }

    /** The color of everything that one looks through. */
    Vector4f getTint() { return tint; }

    /** Whether the way ends here. */
    private boolean pass(Vec3 eye, Vec3 to, BlockPos pos) {
        var state = level.getBlockState(pos);
        var liquid = state.getFluidState();
        boolean clear = state.getBlock() instanceof HalfTransparentBlock || state.getBlock() instanceof BeaconBeamBlock;
        var shape = clear ? state.getShape(level, pos) : state.getVisualShape(level, pos, CollisionContext.empty());
        boolean hit = shape.clip(eye, to, pos) != null;
        if (hit && !clear || liquid.is(FluidTags.LAVA)) return covered = true;
        if (!hit && liquid.is(FluidTags.WATER)) {
            state = liquid.createLegacyBlock();
            hit = true;
        }
        // A whole lake is not darker than a bit of water.
        if (hit && (last == null || last.getBlock() != state.getBlock())) mix(color(state, pos));
        last = hit ? state : null;
        return false;
    }

    private int color(BlockState state, BlockPos pos) {
        if (state.getBlock() instanceof BeaconBeamBlock dyed) return dyed.getColor().getTextureDiffuseColor();
        int color = state.getMapColor(level, pos).col;
        return color == 0 ? -1 : color;
    }

    private void mix(int color) {
        tint.x *= 1 - STRENGTH + STRENGTH * (color >> 16 & 255) / 255;
        tint.y *= 1 - STRENGTH + STRENGTH * (color >> 8 & 255) / 255;
        tint.z *= 1 - STRENGTH + STRENGTH * (color & 255) / 255;
    }
}
