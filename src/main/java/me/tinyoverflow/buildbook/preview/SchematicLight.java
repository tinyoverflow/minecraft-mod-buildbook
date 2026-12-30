package me.tinyoverflow.buildbook.preview;

import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import it.unimi.dsi.fastutil.objects.Object2ShortOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import me.tinyoverflow.buildbook.schematic.Schematic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** How bright it is in and around a schematic, with the rules of Minecraft, as if it stood alone under the open sky. It never changes. */
final class SchematicLight {
    /** Blocks, one byte for each. More would take too much memory. */
    private static final long MOST = 1 << 25;
    private static final int BRIGHTEST = 15;
    private static final int SKY = 0;
    private static final int BLOCK = 4;
    private static final Direction[] SIDES = Direction.values();

    /** What a block does to light. The shapes are null if the light comes through all sides. */
    private record Kind(int dampening, int emission, VoxelShape[] shapes) {
        private static final Kind AIR = new Kind(0, 0, null);

        private static Kind of(BlockState state) {
            VoxelShape[] shapes = null;
            for (Direction it : SIDES) {
                var shape = LightEngine.getOcclusionShape(state, it);
                if (shape.isEmpty()) continue;
                if (shapes == null) shapes = new VoxelShape[SIDES.length];
                shapes[it.ordinal()] = shape;
            }
            return new Kind(state.getLightDampening(), state.getLightEmission(), shapes);
        }

        private VoxelShape shape(Direction side) { return shapes == null || shapes[side.ordinal()] == null ? Shapes.empty() : shapes[side.ordinal()]; }
        /** For example between two slabs. */
        private boolean closes(Kind next, Direction side) { return (shapes != null || next.shapes != null) && Shapes.faceShapeOccludes(shape(side), next.shape(side.getOpposite())); }
    }

    /** One more block on each side, because the outer faces are as bright as the air in front of them. */
    private final int width;
    private final int height;
    private final int depth;
    /** The light of blocks in the upper half of each byte, and that of the sky in the lower one. */
    private final byte[] levels;

    private SchematicLight(Schematic schematic) {
        width = schematic.getWidth() + 2;
        height = schematic.getHeight() + 2;
        depth = schematic.getDepth() + 2;
        levels = new byte[width * height * depth];
        var kinds = new ArrayList<Kind>(List.of(Kind.AIR));
        short[] blocks = read(schematic, kinds);
        shine(blocks, kinds);
        glow(blocks, kinds);
    }

    /** Takes a while. Null if it is too large. */
    static SchematicLight of(Schematic schematic) {
        return (schematic.getWidth() + 2L) * (schematic.getHeight() + 2L) * (schematic.getDepth() + 2L) > MOST ? null : new SchematicLight(schematic);
    }

    private int index(int x, int y, int z) { return ((y + 1) * depth + z + 1) * width + x + 1; }

    /** The kind of each block, which is much faster than to look them up again and again. */
    private short[] read(Schematic schematic, List<Kind> kinds) {
        var blocks = new short[levels.length];
        var known = new Object2ShortOpenHashMap<BlockState>();
        for (long section : schematic.getSections()) {
            int left = SectionPos.x(section) * 16;
            int bottom = SectionPos.y(section) * 16;
            int back = SectionPos.z(section) * 16;
            for (int y = bottom; y < Math.min(bottom + 16, schematic.getHeight()); y++) for (int z = back; z < Math.min(back + 16, schematic.getDepth()); z++) for (int x = left; x < Math.min(left + 16, schematic.getWidth()); x++) {
                var state = schematic.get(x, y, z);
                if (state.isAir()) continue;
                blocks[index(x, y, z)] = known.computeIfAbsent(state, it -> {
                    kinds.add(Kind.of(state));
                    return (short) (kinds.size() - 1);
                });
            }
        }
        return blocks;
    }

    /** From the sky straight down it does not get darker, only to the sides. */
    private void shine(short[] blocks, List<Kind> kinds) {
        int layer = width * depth;
        for (int column = 0; column < layer; column++) {
            var above = Kind.AIR;
            for (int at = levels.length - layer + column; at >= 0; at -= layer) {
                var kind = kinds.get(blocks[at] & 0xffff);
                if (kind.dampening > 0 || above.closes(kind, Direction.DOWN)) break;
                levels[at] = BRIGHTEST;
                above = kind;
            }
        }
        var queue = new IntArrayFIFOQueue();
        for (int i = 0; i < levels.length; i++) if (levels[i] == BRIGHTEST && isAtShadow(i)) queue.enqueue(i);
        spread(blocks, kinds, queue, SKY);
    }

    private boolean isAtShadow(int i) {
        for (Direction it : SIDES) {
            int next = next(i, it);
            if (next >= 0 && levels[next] < BRIGHTEST) return true;
        }
        return false;
    }

    private void glow(short[] blocks, List<Kind> kinds) {
        var queue = new IntArrayFIFOQueue();
        for (int i = 0; i < blocks.length; i++) {
            int emission = kinds.get(blocks[i] & 0xffff).emission;
            if (emission == 0) continue;
            levels[i] |= (byte) (emission << BLOCK);
            queue.enqueue(i);
        }
        spread(blocks, kinds, queue, BLOCK);
    }

    private void spread(short[] blocks, List<Kind> kinds, IntArrayFIFOQueue queue, int shift) {
        while (!queue.isEmpty()) {
            int from = queue.dequeueInt();
            int level = levels[from] >> shift & 15;
            if (level <= 1) continue;
            var kind = kinds.get(blocks[from] & 0xffff);
            boolean ground = from < width * depth;
            for (Direction side : SIDES) {
                // Buildings stand on something, so nothing comes in from below.
                if (ground && side == Direction.UP) continue;
                int to = next(from, side);
                if (to < 0) continue;
                var next = kinds.get(blocks[to] & 0xffff);
                int rest = level - Math.max(1, next.dampening);
                if (rest <= (levels[to] >> shift & 15) || kind.closes(next, side)) continue;
                levels[to] = (byte) (levels[to] & ~(15 << shift) | rest << shift);
                queue.enqueue(to);
            }
        }
    }

    /** Less than 0 if there is nothing anymore. */
    private int next(int i, Direction side) {
        int x = i % width + side.getStepX();
        int z = i / width % depth + side.getStepZ();
        int y = i / width / depth + side.getStepY();
        return x < 0 || y < 0 || z < 0 || x >= width || y >= height || z >= depth ? -1 : (y * depth + z) * width + x;
    }

    /** From 0 to 15. Further outside there is only the sky. */
    int get(LightLayer layer, BlockPos pos) {
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        if (x < -1 || y < -1 || z < -1 || x > width - 2 || y > height - 2 || z > depth - 2) return layer == LightLayer.SKY ? BRIGHTEST : 0;
        return levels[index(x, y, z)] >> (layer == LightLayer.SKY ? SKY : BLOCK) & 15;
    }
}
