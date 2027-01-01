package me.tinyoverflow.buildbook.site;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.shorts.ShortArrayList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.bookbinder.api.selection.Placement;
import me.tinyoverflow.buildbook.core.Contents;
import me.tinyoverflow.buildbook.core.Tally;
import me.tinyoverflow.buildbook.count.BlockItems;
import me.tinyoverflow.buildbook.schematic.Layers;
import me.tinyoverflow.buildbook.schematic.Layout;
import me.tinyoverflow.buildbook.schematic.Schematic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;

/** Which block should be where. Only blocks that need items. The keys are those of {@link SectionPos#asLong}. */
public final class Blueprint {
    private static final class Part {
        /** 12 bits: y, z and x inside of the section. */
        private final ShortArrayList places = new ShortArrayList();
        private final List<BlockState> states = new ArrayList<>();
        /** In the world. */
        private final IntArrayList layers = new IntArrayList();
        private int lowest = Layers.ALL;
        private int highest = Integer.MIN_VALUE;
        /** Like above, but without what is not wanted. Empty if that was not needed yet. */
        private Set<String> unwanted = Set.of();
        private int lowestWanted;
        private final Map<String, Integer> needed = new HashMap<>();
    }

    private final Map<Long, Part> parts = new HashMap<>();
    private final Map<String, Integer> needed = new HashMap<>();
    private BlockBox bounds;
    private Layers layers = Layers.PLAIN;
    private Fittings fittings = Fittings.none();

    /** @param open the lowest layer with something missing or wrong, {@link Layers#ALL} if there is none */
    record Found(Tally tally, int open) {}

    /**
     * Null if the schematic does not fit there, because its file was changed.
     *
     * @param complete whether frames, paintings, armor stands and texts on signs belong to it
     */
    static Blueprint of(Schematic schematic, Placement placement, boolean complete) {
        var layout = Layout.of(schematic, placement);
        if (layout == null) return null;
        var blueprint = new Blueprint();
        var box = layout.localBox();
        var rotation = layout.rotation();
        blueprint.layers = Layers.of(schematic, box);
        for (long section : schematic.getSections()) {
            int left = SectionPos.x(section) * 16;
            int bottom = SectionPos.y(section) * 16;
            int front = SectionPos.z(section) * 16;
            for (int y = Math.max(bottom, box.minY()); y <= Math.min(bottom + 15, box.maxY()); y++)
                for (int z = Math.max(front, box.minZ()); z <= Math.min(front + 15, box.maxZ()); z++)
                    for (int x = Math.max(left, box.minX()); x <= Math.min(left + 15, box.maxX()); x++) {
                        var state = schematic.get(x, y, z);
                        if (!state.isAir()) blueprint.add(layout.worldX(x, z), layout.worldY(y), layout.worldZ(x, z), layout.worldY(blueprint.layers.of(x, y, z)), state.rotate(rotation));
                    }
        }
        blueprint.fittings = Fittings.of(schematic, layout, complete);
        for (Contents it : blueprint.fittings.getItems()) it.items().forEach((item, count) -> blueprint.needed.merge(item, count, Integer::sum));
        return blueprint;
    }

    public void add(int x, int y, int z, BlockState state) { add(x, y, z, y, state); }

    private void add(int x, int y, int z, int layer, BlockState state) {
        Contents contents = BlockItems.of(state);
        if (contents.isEmpty()) return;
        Part part = parts.computeIfAbsent(SectionPos.asLong(x >> 4, y >> 4, z >> 4), it -> new Part());
        part.places.add((short) index(x, y, z));
        part.states.add(state);
        part.layers.add(layer);
        part.lowest = Math.min(part.lowest, layer);
        part.highest = Math.max(part.highest, layer);
        contents.items().forEach((item, count) -> {
            needed.merge(item, count, Integer::sum);
            part.needed.merge(item, count, Integer::sum);
        });
    }

    static int index(int x, int y, int z) {
        return (y & 15) << 8 | (z & 15) << 4 | x & 15;
    }

    /** Around all sections with something in them. Null if there are none. */
    BlockBox getBounds() {
        if (bounds == null) for (long it : parts.keySet()) {
            int x = SectionPos.x(it) * 16;
            int y = SectionPos.y(it) * 16;
            int z = SectionPos.z(it) * 16;
            bounds = bounds == null ? new BlockBox(x, y, z, x + 15, y + 15, z + 15) : new BlockBox(Math.min(bounds.minX(), x), Math.min(bounds.minY(), y), Math.min(bounds.minZ(), z),
                Math.max(bounds.maxX(), x + 15), Math.max(bounds.maxY(), y + 15), Math.max(bounds.maxZ(), z + 15));
        }
        return bounds;
    }

    /** All items together. */
    public Map<String, Integer> getNeeded() { return Map.copyOf(needed); }
    public Set<Long> getSections() { return Set.copyOf(parts.keySet()); }
    public boolean has(long section) { return parts.containsKey(section); }

    Fittings getFittings() { return fittings; }

    /** Of the schematic, without the place in the world. */
    Layers getLayers() { return layers; }
    /** Where one begins in this section, {@link Layers#ALL} if nothing in it is wanted. */
    int getLowest(long section, Set<String> unwanted) {
        Part part = parts.get(section);
        if (unwanted.isEmpty()) return part.lowest;
        if (!unwanted.equals(part.unwanted)) {
            part.unwanted = unwanted;
            part.lowestWanted = Layers.ALL;
            for (int i = 0; i < part.states.size(); i++) if (!BlockItems.isUnwanted(part.states.get(i), unwanted)) part.lowestWanted = Math.min(part.lowestWanted, part.layers.getInt(i));
        }
        return part.lowestWanted;
    }

    /**
     * Compares a section with what is there.
     *
     * @param unwanted items that may be missing. They are still counted, so that nothing is lost if the player wants them again
     */
    Found compare(long section, Blocks blocks, Set<String> unwanted) {
        Part part = parts.get(section);
        var tally = new Tally();
        int open = Layers.ALL;
        if (part == null) return new Found(tally, open);
        for (int i = 0; i < part.places.size(); i++) {
            int place = part.places.getShort(i);
            var state = part.states.get(i);
            var match = BlockItems.compare(blocks.get(place & 15, place >> 8, place >> 4 & 15), state);
            if (!BlockItems.isDone(match, state, unwanted)) open = Math.min(open, part.layers.getInt(i));
            match.contents().items().forEach((item, count) -> tally.add(item, count, match.wrong() && !item.equals(BlockItems.WATER) ? count : 0));
        }
        return new Found(tally, open);
    }

    /** Where the whole schematic begins. */
    int getLowest() { return parts.values().stream().mapToInt(it -> it.lowest).min().orElse(0); }

    /** Whether some of a layer is in this section. */
    boolean reaches(long section, int layer) {
        Part part = parts.get(section);
        return part.lowest <= layer && layer <= part.highest;
    }

    /**
     * What a section has of one layer.
     *
     * @param blocks null if they are not known
     * @param needed all items of the layer are added to it
     * @param tally and those that are built
     */
    void count(long section, int layer, Blocks blocks, Map<String, Integer> needed, Tally tally) {
        Part part = parts.get(section);
        for (int i = 0; i < part.places.size(); i++) {
            if (part.layers.getInt(i) != layer) continue;
            var state = part.states.get(i);
            BlockItems.of(state).items().forEach((item, count) -> needed.merge(item, count, Integer::sum));
            if (blocks == null) continue;
            int place = part.places.getShort(i);
            var match = BlockItems.compare(blocks.get(place & 15, place >> 8, place >> 4 & 15), state);
            match.contents().items().forEach((item, count) -> tally.add(item, count, match.wrong() && !item.equals(BlockItems.WATER) ? count : 0));
        }
    }

    /** How many of an item belong into a section. */
    int getNeeded(long section, String item) { return parts.get(section).needed.getOrDefault(item, 0); }

    /** Where an item is missing in a section, or is the wrong way around. */
    List<BlockPos> findOpen(long section, Blocks blocks, String item) {
        Part part = parts.get(section);
        var open = new ArrayList<BlockPos>();
        for (int i = 0; i < part.places.size(); i++) {
            var state = part.states.get(i);
            int wanted = BlockItems.of(state).count(item);
            if (wanted == 0) continue;
            int place = part.places.getShort(i);
            int x = place & 15;
            int y = place >> 8;
            int z = place >> 4 & 15;
            var match = BlockItems.compare(blocks.get(x, y, z), state);
            if (match.contents().count(item) < wanted || match.wrong() && !item.equals(BlockItems.WATER)) open.add(new BlockPos(SectionPos.x(section) * 16 + x, SectionPos.y(section) * 16 + y, SectionPos.z(section) * 16 + z));
        }
        return open;
    }

    /** What stands in a section, from 0 to 15. */
    public interface Blocks {
        BlockState get(int x, int y, int z);
    }
}
