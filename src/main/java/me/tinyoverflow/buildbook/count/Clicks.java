package me.tinyoverflow.buildbook.count;

import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** The clicks on one note block that the server has not answered yet. Without them, who clicks fast would see an old note and miss the right one. */
public final class Clicks {
    private static final int NOTES = BlockStateProperties.NOTE.getPossibleValues().size();
    /** In milliseconds. Then the server has ignored them. */
    private static final long PATIENCE = 2000;

    /** What the server has said. */
    private int known;
    private int open;
    private long last;

    public Clicks(int note) { known = note; }

    /** The note as it will be, as soon as the server has answered everything. */
    public int see(int note, long now) {
        open = Math.max(0, open - Math.floorMod(note - known, NOTES));
        known = note;
        if (now - last > PATIENCE) open = 0;
        return (known + open) % NOTES;
    }

    /**
     * Whether the click may reach the block. Once it has the right note, it may not.
     *
     * @param wanted the planned note, or -1 if every click counts
     */
    public boolean click(int note, int wanted, long now) {
        if (see(note, now) == wanted) return false;
        last = now;
        open++;
        return true;
    }
}
