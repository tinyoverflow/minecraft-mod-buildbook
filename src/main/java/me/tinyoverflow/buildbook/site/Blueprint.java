package me.tinyoverflow.buildbook.site;

import it.unimi.dsi.fastutil.shorts.ShortArrayList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import me.tinyoverflow.buildbook.core.Contents;
import me.tinyoverflow.buildbook.core.Tally;
import me.tinyoverflow.buildbook.count.BlockItems;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;

/** Which block should be where. Only blocks that need items. The keys are those of {@link SectionPos#asLong}. */
public final class Blueprint {
    private static final class Part {
        /** 12 bits: y, z and x inside of the section. */
        private final ShortArrayList places = new ShortArrayList();
        private final List<BlockState> states = new ArrayList<>();
    }

    private final Map<Long, Part> parts = new HashMap<>();
    private final Map<String, Integer> needed = new HashMap<>();

    public void add(int x, int y, int z, BlockState state) {
        Contents contents = BlockItems.of(state);
        if (contents.isEmpty()) return;
        Part part = parts.computeIfAbsent(SectionPos.asLong(x >> 4, y >> 4, z >> 4), it -> new Part());
        part.places.add((short) index(x, y, z));
        part.states.add(state);
        contents.items().forEach((item, count) -> needed.merge(item, count, Integer::sum));
    }

    static int index(int x, int y, int z) {
        return (y & 15) << 8 | (z & 15) << 4 | x & 15;
    }

    /** All items together. */
    public Map<String, Integer> getNeeded() { return Map.copyOf(needed); }
    public Set<Long> getSections() { return Set.copyOf(parts.keySet()); }
    public boolean has(long section) { return parts.containsKey(section); }

    /** Compares a section with what is there. */
    Tally compare(long section, Blocks blocks) {
        Part part = parts.get(section);
        var tally = new Tally();
        if (part == null) return tally;
        for (int i = 0; i < part.places.size(); i++) {
            int place = part.places.getShort(i);
            var match = BlockItems.compare(blocks.get(place & 15, place >> 8, place >> 4 & 15), part.states.get(i));
            match.contents().items().forEach((item, count) -> tally.add(item, count, match.wrong() ? count : 0));
        }
        return tally;
    }

    /** What stands in a section, from 0 to 15. */
    interface Blocks {
        BlockState get(int x, int y, int z);
    }
}
