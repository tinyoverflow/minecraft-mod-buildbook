package me.tinyoverflow.buildbook.schematic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;

/** The blocks in a part of the world as they were at one moment. After that it does not need the world anymore, so it can be used in the background. */
public final class Capture {
    private final BlockBox box;
    /** Only those that are not empty. */
    private final Map<Long, LevelChunkSection> sections;

    /** With the position in the world. */
    private final List<Fitting> fittings;

    private Capture(BlockBox box, Map<Long, LevelChunkSection> sections, List<Fitting> fittings) {
        this.box = box;
        this.sections = sections;
        this.fittings = fittings;
    }

    /**
     * From the thread of the game. Null if the player is too far away from a part of it to know its blocks.
     *
     * @param complete whether frames, paintings, armor stands and texts on signs belong to it
     */
    public static Capture of(ClientLevel level, BlockBox box, boolean complete) {
        var fittings = new ArrayList<Fitting>();
        var sections = new HashMap<Long, LevelChunkSection>();
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
            var chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
            if (chunk == null) return null;
            if (complete) chunk.getBlockEntities().forEach((pos, it) -> {
                if (it instanceof SignBlockEntity && contains(box, pos)) add(fittings, Fitting.ofSign(it.saveCustomOnly(level.registryAccess()), pos.immutable()));
            });
            for (int y = Math.max(box.minY() >> 4, level.getMinSectionY()); y <= Math.min(box.maxY() >> 4, level.getMaxSectionY()); y++) {
                var section = chunk.getSection(level.getSectionIndexFromSectionY(y));
                if (!section.hasOnlyAir()) sections.put(SectionPos.asLong(x, y, z), section.copy());
            }
        }
        if (complete) for (Entity it : level.getEntitiesOfClass(Entity.class, new AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1))) {
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(it.getType()).toString();
            if (!Fitting.isKnown(id)) continue;
            var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            it.saveWithoutId(output);
            var fitting = Fitting.ofEntity(id, output.buildResult(), it.position());
            if (fitting != null && contains(box, fitting.pos())) fittings.add(fitting);
        }
        return new Capture(box, sections, fittings);
    }

    private static void add(List<Fitting> all, Fitting fitting) {
        if (fitting != null) all.add(fitting);
    }

    private static boolean contains(BlockBox box, BlockPos pos) { return box.contains(pos.getX(), pos.getY(), pos.getZ()); }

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

    /** Whether there is nothing. */
    public boolean isEmpty() {
        var empty = new boolean[] {true};
        forBlocks((x, y, z, state) -> empty[0] = false);
        return empty[0] && fittings.isEmpty();
    }

    /** The smallest box around everything. */
    private BlockBox trimmed() {
        int[] at = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        Action action = (x, y, z, state) -> {
            at[0] = Math.min(at[0], x);
            at[1] = Math.min(at[1], y);
            at[2] = Math.min(at[2], z);
            at[3] = Math.max(at[3], x);
            at[4] = Math.max(at[4], y);
            at[5] = Math.max(at[5], z);
            return true;
        };
        forBlocks(action);
        for (Fitting it : fittings) action.accept(it.pos().getX(), it.pos().getY(), it.pos().getZ(), null);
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
        for (Fitting it : fittings) schematic.add(it.moved(-part.minX(), -part.minY(), -part.minZ()));
        return schematic;
    }
}
