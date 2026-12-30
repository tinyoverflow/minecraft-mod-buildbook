package me.tinyoverflow.buildbook.preview;

import java.util.BitSet;
import java.util.Map;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.buildbook.schematic.Layers;
import me.tinyoverflow.buildbook.schematic.Schematic;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;

/**
 * What of a schematic can be seen, without what was cut off or is built already.
 *
 * @param built the keys are those of {@link SectionPos#asLong}, and the bits those of {@link #index}
 * @param wrong like {@code built}, for what is placed the wrong way around, or is another block. Empty if that is not marked
 * @param top the highest layer that can be seen
 * @param looks how the fittings of the schematic are shown, see {@link me.tinyoverflow.buildbook.site.Fittings}
 * @param tint where the color of grass and leaves comes from
 * @param light null if everything is bright, so it can also be seen at night
 */
record GhostBlocks(Schematic schematic, BlockBox box, Map<Long, BitSet> built, Map<Long, BitSet> wrong, Layers layers, int top, byte[] looks, ClientLevel level, BlockPos tint, SchematicLight light) implements BlockAndTintGetter, BlockGetter {
    static int index(int x, int y, int z) { return (y & 15) << 8 | (z & 15) << 4 | x & 15; }

    boolean isWrong(BlockPos pos) {
        var turned = wrong.get(SectionPos.asLong(pos));
        return turned != null && turned.get(index(pos.getX(), pos.getY(), pos.getZ()));
    }

    /** Whether it was not cut off, and is not too high. */
    boolean isInside(int x, int y, int z) { return box.contains(x, y, z) && (top == Layers.ALL || layers.of(x, y, z) <= top); }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        if (!isInside(x, y, z)) return Blocks.AIR.defaultBlockState();
        var done = built.get(SectionPos.asLong(x >> 4, y >> 4, z >> 4));
        return done != null && done.get(index(x, y, z)) ? Blocks.AIR.defaultBlockState() : schematic.get(x, y, z);
    }

    @Override
    public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    @Override
    public BlockEntity getBlockEntity(BlockPos pos) { return null; }
    @Override
    public CardinalLighting cardinalLighting() { return CardinalLighting.DEFAULT; }
    @Override
    public LevelLightEngine getLightEngine() { return LevelLightEngine.EMPTY; }
    @Override
    public int getBrightness(LightLayer layer, BlockPos pos) { return light == null ? 15 : light.get(layer, pos); }
    @Override
    public int getBlockTint(BlockPos pos, ColorResolver color) { return level.getBlockTint(tint, color); }
    @Override
    public int getHeight() { return schematic.getHeight(); }
    @Override
    public int getMinY() { return 0; }
}
