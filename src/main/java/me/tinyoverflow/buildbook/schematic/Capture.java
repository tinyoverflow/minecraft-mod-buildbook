package me.tinyoverflow.buildbook.schematic;

import java.util.HashMap;
import java.util.Map;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** The blocks in a part of the world as they were at one moment. After that it does not need the world anymore, so it can be used in the background. */
public final class Capture {
    private final BlockBox box;
    /** Only those that are not empty. */
    private final Map<Long, LevelChunkSection> sections;

    private Capture(BlockBox box, Map<Long, LevelChunkSection> sections) {
        this.box = box;
        this.sections = sections;
    }

    /** From the thread of the game. Null if the player is too far away from a part of it to know its blocks. */
    public static Capture of(ClientLevel level, BlockBox box) {
        var sections = new HashMap<Long, LevelChunkSection>();
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
            var chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
            if (chunk == null) return null;
            for (int y = Math.max(box.minY() >> 4, level.getMinSectionY()); y <= Math.min(box.maxY() >> 4, level.getMaxSectionY()); y++) {
                var section = chunk.getSection(level.getSectionIndexFromSectionY(y));
                if (!section.hasOnlyAir()) sections.put(SectionPos.asLong(x, y, z), section.copy());
            }
        }
        return new Capture(box, sections);
    }

    public BlockBox getBox() { return box; }

    private interface Action {
        /** @return whether to go on */
        boolean accept(int x, int y, int z, BlockState state);
    }

    /** Everything but air, with the position in the world. */
    private void forBlocks(Action action) {
        for (var it : sections.entrySet()) {
            int left = SectionPos.x(it.getKey()) << 4;
            int bottom = SectionPos.y(it.getKey()) << 4;
            int front = SectionPos.z(it.getKey()) << 4;
            for (int y = Math.max(bottom, box.minY()); y <= Math.min(bottom + 15, box.maxY()); y++)
                for (int z = Math.max(front, box.minZ()); z <= Math.min(front + 15, box.maxZ()); z++)
                    for (int x = Math.max(left, box.minX()); x <= Math.min(left + 15, box.maxX()); x++) {
                        var state = it.getValue().getBlockState(x & 15, y & 15, z & 15);
                        // A block that a piston moves right now is not one that can be built.
                        if (!state.isAir() && !state.is(Blocks.MOVING_PISTON) && !action.accept(x, y, z, state)) return;
                    }
        }
    }

    /** Whether there is only air. */
    public boolean isEmpty() {
        var empty = new boolean[] {true};
        forBlocks((x, y, z, state) -> empty[0] = false);
        return empty[0];
    }

    /** The smallest box around all blocks. */
    private BlockBox trimmed() {
        int[] at = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        forBlocks((x, y, z, state) -> {
            at[0] = Math.min(at[0], x);
            at[1] = Math.min(at[1], y);
            at[2] = Math.min(at[2], z);
            at[3] = Math.max(at[3], x);
            at[4] = Math.max(at[4], y);
            at[5] = Math.max(at[5], z);
            return true;
        });
        return at[0] > at[3] ? box : new BlockBox(at[0], at[1], at[2], at[3], at[4], at[5]);
    }

    /** @param trims whether empty space at the edges is left out */
    Schematic toSchematic(boolean trims) {
        var part = trims ? trimmed() : box;
        var schematic = new Schematic(part.width(), part.height(), part.depth());
        forBlocks((x, y, z, state) -> {
            schematic.set(x - part.minX(), y - part.minY(), z - part.minZ(), state);
            return true;
        });
        return schematic;
    }
}
