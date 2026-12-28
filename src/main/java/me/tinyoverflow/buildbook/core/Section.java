package me.tinyoverflow.buildbook.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.IntPredicate;

/**
 * 16 x 16 x 16 blocks of a site. Remembers what stood there before the building began, because that does not count.
 * As soon as something of it is gone, it is forgotten. So it counts if the player places it again.
 */
public final class Section {
    public static final int SIZE = 16 * 16 * 16;

    /** The first one is always nothing. */
    private final List<Contents> palette;
    /** Index in the palette for every block, null if there was nothing at all. */
    private short[] before;
    private Tally tally = new Tally();
    /** What {@link #getBytes} has made, null if something has changed since. */
    private byte[] bytes;

    /** @param now what stands there, {@link #SIZE} long */
    public Section(Contents[] now) {
        palette = new ArrayList<>(List.of(Contents.NOTHING));
        var known = new HashMap<Contents, Short>(Map.of(Contents.NOTHING, (short) 0));
        Contents last = Contents.NOTHING;
        short index = 0;
        for (int i = 0; i < SIZE; i++) {
            if (now[i] != last) {
                last = now[i];
                index = known.computeIfAbsent(last, it -> {
                    palette.add(it);
                    return (short) (palette.size() - 1);
                });
            }
            if (index != 0) set(i, index);
        }
    }

    /** From a file. */
    public Section(List<Contents> palette, short[] before, Tally tally) {
        if (palette.isEmpty() || !palette.getFirst().isEmpty()) throw new IllegalArgumentException("The first contents must be nothing");
        if (before != null) {
            if (before.length != SIZE) throw new IllegalArgumentException("Impossible size: " + before.length);
            for (short index : before) if (index < 0 || index >= palette.size()) throw new IllegalArgumentException("Impossible index: " + index);
        }
        this.palette = new ArrayList<>(palette);
        this.before = before;
        this.tally = tally;
    }

    /**
     * The same blocks after the site has got other corners. Needs an {@link #update} afterwards.
     *
     * @param now what stands there
     * @param inside whether a block is inside of the new corners
     * @param known whether it was inside of the old ones
     */
    public Section resized(Contents[] now, IntPredicate inside, IntPredicate known) {
        var start = new Contents[SIZE];
        for (int i = 0; i < SIZE; i++) start[i] = !inside.test(i) ? Contents.NOTHING : !known.test(i) ? now[i] : before == null ? Contents.NOTHING : palette.get(before[i]);
        return new Section(start);
    }

    private void set(int block, short index) {
        if (before == null) before = new short[SIZE];
        before[block] = index;
        bytes = null;
    }

    private short indexOf(Contents contents) {
        int index = palette.indexOf(contents);
        if (index >= 0) return (short) index;
        palette.add(contents);
        return (short) (palette.size() - 1);
    }

    /**
     * Counts what was built, from what stands there now. True if something is different from the last time.
     *
     * @param same whether an old block has turned into the new one all by itself
     */
    public boolean update(Contents[] now, BiPredicate<Contents, Contents> same) {
        var fresh = new Tally();
        boolean forgotten = false;
        var counts = new HashMap<String, Integer>();
        for (int i = 0; i < SIZE; i++) {
            short index = before == null ? 0 : before[i];
            Contents here = now[i];
            if (index == 0) {
                if (here != Contents.NOTHING) here.items().forEach((item, count) -> counts.merge(item, count, Integer::sum));
                continue;
            }
            Contents old = palette.get(index);
            if (old.equals(here) || same.test(old, here)) continue;
            Contents still = old.common(here);
            if (!still.equals(old)) {
                set(i, indexOf(still));
                forgotten = true;
            }
            here.items().forEach((item, count) -> {
                if (count > still.count(item)) counts.merge(item, count - still.count(item), Integer::sum);
            });
        }
        counts.forEach((item, count) -> fresh.add(item, count, 0));
        boolean changed = forgotten || !fresh.equals(tally);
        tally = fresh;
        return changed;
    }

    /** How many of these items stood there before. */
    public int countBefore(Set<String> items) {
        if (before == null) return 0;
        int[] matching = palette.stream().mapToInt(it -> it.items().entrySet().stream().filter(entry -> items.contains(entry.getKey())).mapToInt(Map.Entry::getValue).sum()).toArray();
        int sum = 0;
        for (short index : before) sum += matching[index];
        return sum;
    }

    /** What stood there before counts too from the next {@link #update} on. */
    public void include(Set<String> items) {
        palette.replaceAll(it -> it.without(items));
    }

    public Tally getTally() { return tally; }
    public List<Contents> getPalette() { return List.copyOf(palette); }
    /** The index in the palette for every block, two bytes each. Null if there was nothing. Do not change it. */
    public byte[] getBytes() {
        if (bytes == null && before != null) {
            var all = new byte[SIZE * 2];
            for (int i = 0; i < SIZE; i++) {
                all[2 * i] = (byte) (before[i] >> 8);
                all[2 * i + 1] = (byte) before[i];
            }
            bytes = all;
        }
        return bytes;
    }
}
