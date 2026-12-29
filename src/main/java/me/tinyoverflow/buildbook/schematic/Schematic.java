package me.tinyoverflow.buildbook.schematic;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.state.BlockState;

/** The blocks of a building, and what hangs and stands in it. Its lower north-western corner is at 0, 0, 0. Everything that was not set is air. */
public final class Schematic {
    private static final int LARGEST_PALETTE = 0xffff;
    /** Each one is drawn on its own, and a file could have any number of them. */
    private static final int MOST_FITTINGS = 20_000;

    private final int width;
    private final int height;
    private final int depth;
    private final List<BlockState> palette = new ArrayList<>();
    private final Object2IntOpenHashMap<BlockState> ids = new Object2IntOpenHashMap<>();
    /** Only those that are not empty. The keys are those of {@link SectionPos#asLong}, and each number is one of the palette. */
    private final Map<Long, short[]> sections = new HashMap<>();
    private final List<Fitting> fittings = new ArrayList<>();

    public Schematic(int width, int height, int depth) {
        if (width < 1 || height < 1 || depth < 1) throw new IllegalArgumentException("Nothing can be " + width + " x " + height + " x " + depth);
        this.width = width;
        this.height = height;
        this.depth = depth;
        palette.add(Blocks.AIR.defaultBlockState());
    }

    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public int getDepth() { return depth; }
    /** All different blocks. */
    public List<BlockState> getPalette() { return List.copyOf(palette); }
    /** The keys are those of {@link SectionPos#asLong}. */
    public Set<Long> getSections() { return sections.keySet(); }

    /** Frames, paintings, armor stands and texts on signs. Each one is in one of the sections. */
    public List<Fitting> getFittings() { return Collections.unmodifiableList(fittings); }

    /** After all blocks. Ignored if it does not belong there. */
    void add(Fitting fitting) {
        var pos = fitting.pos();
        if (pos.getX() < 0 || pos.getY() < 0 || pos.getZ() < 0 || pos.getX() >= width || pos.getY() >= height || pos.getZ() >= depth || fittings.size() == MOST_FITTINGS) return;
        if (fitting.kind() == Fitting.Kind.SIGN && !(get(pos.getX(), pos.getY(), pos.getZ()).getBlock() instanceof SignBlock)) return;
        sections.computeIfAbsent(SectionPos.asLong(pos), it -> new short[4096]);
        fittings.add(fitting);
    }

    private static int index(int x, int y, int z) { return (y & 15) << 8 | (z & 15) << 4 | x & 15; }

    void set(int x, int y, int z, BlockState state) {
        if (x < 0 || y < 0 || z < 0 || x >= width || y >= height || z >= depth) throw new IllegalArgumentException("A block is outside of the building");
        long key = SectionPos.asLong(x >> 4, y >> 4, z >> 4);
        short[] section = sections.get(key);
        if (state.isAir()) {
            // Two parts can overlap.
            if (section != null) section[index(x, y, z)] = 0;
            return;
        }
        int id = ids.computeIfAbsent(state, it -> {
            if (palette.size() > LARGEST_PALETTE) throw new IllegalArgumentException("Too many different blocks");
            palette.add(state);
            return palette.size() - 1;
        });
        if (section == null) sections.put(key, section = new short[4096]);
        section[index(x, y, z)] = (short) id;
    }

    /** Takes out what nobody can see, see {@link #visible}. */
    void hideInvisible() { palette.replaceAll(Schematic::visible); }

    /** Light and barriers are only for maps. Without cheats nobody gets them, and they would be missing forever. Water in them stays. */
    public static BlockState visible(BlockState state) {
        return state.is(Blocks.LIGHT) || state.is(Blocks.BARRIER) ? state.getFluidState().createLegacyBlock() : state;
    }

    /** Also outside of it, there is only air. */
    public BlockState get(int x, int y, int z) {
        short[] section = sections.get(SectionPos.asLong(x >> 4, y >> 4, z >> 4));
        return palette.get(section == null ? 0 : section[index(x, y, z)] & 0xffff);
    }
}
