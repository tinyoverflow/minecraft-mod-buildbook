package me.tinyoverflow.buildbook.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SectionTest {
    private static final Contents STONE = Contents.of("stone", 1);
    private static final Contents SLAB = Contents.of("slab", 1);
    private static final Contents SLABS = Contents.of("slab", 2);

    private static final Contents DIRT = Contents.of("dirt", 1);
    private static final Contents GRASS = Contents.of("grass", 1);

    private final Contents[] world = new Contents[Section.SIZE];

    SectionTest() {
        Arrays.fill(world, Contents.NOTHING);
    }

    private int built(Section section, String item) {
        section.update(world, (old, now) -> old.equals(DIRT) && now.equals(GRASS));
        return section.getTally().get(item).built();
    }

    @Test
    void onlyNewBlocksCount() {
        world[0] = STONE;
        var section = new Section(world);
        assertEquals(0, built(section, "stone"));
        world[1] = STONE;
        assertEquals(1, built(section, "stone"));
        world[1] = Contents.NOTHING;
        assertEquals(0, built(section, "stone"));
    }

    @Test
    void whatWasRemovedCountsWhenItIsPlacedAgain() {
        world[0] = STONE;
        var section = new Section(world);
        world[0] = Contents.NOTHING;
        assertEquals(0, built(section, "stone"));
        world[0] = STONE;
        assertEquals(1, built(section, "stone"));
    }

    @Test
    void aSecondSlabCounts() {
        world[7] = SLAB;
        var section = new Section(world);
        world[7] = SLABS;
        assertEquals(1, built(section, "slab"));
        world[8] = SLABS;
        assertEquals(3, built(section, "slab"));
    }

    @Test
    void whatIsThereCanBeIncluded() {
        world[0] = STONE;
        world[1] = new Contents(Map.of("pot", 1, "poppy", 1));
        world[2] = SLABS;
        var section = new Section(world);
        assertEquals(3, section.countBefore(Set.of("stone", "slab")));
        section.include(Set.of("stone", "pot"));
        assertEquals(1, built(section, "stone"));
        assertEquals(1, built(section, "pot"));
        assertEquals(0, built(section, "poppy"));
        assertEquals(0, built(section, "slab"));
    }

    @Test
    void whatChangesByItselfIsNotBuilt() {
        world[0] = DIRT;
        var section = new Section(world);
        world[0] = GRASS;
        assertEquals(0, built(section, "grass"));
        world[0] = DIRT;
        assertEquals(0, built(section, "dirt"));
        world[0] = Contents.NOTHING;
        built(section, "dirt");
        world[0] = GRASS;
        assertEquals(1, built(section, "grass"));
    }

    @Test
    void saysWhetherSomethingChanged() {
        world[0] = STONE;
        var section = new Section(world);
        assertFalse(section.update(world, (old, now) -> old.equals(DIRT) && now.equals(GRASS)));
        world[0] = Contents.NOTHING;
        // Nothing is counted, but the file has to know that the old block is gone.
        assertTrue(section.update(world, (old, now) -> old.equals(DIRT) && now.equals(GRASS)));
        assertFalse(section.update(world, (old, now) -> old.equals(DIRT) && now.equals(GRASS)));
    }

    @Test
    void whatWasBuiltStillCountsWhenTheSiteGrows() {
        world[0] = STONE;
        var section = new Section(world);
        world[1] = STONE;
        world[2] = STONE;
        assertEquals(2, built(section, "stone"));
        world[8] = STONE;
        // The site had the blocks 0 to 7, and now it has 1 to 15.
        var resized = section.resized(world, it -> it > 0 && it < 16, it -> it < 8);
        world[0] = Contents.NOTHING;
        assertEquals(2, built(resized, "stone"));
        world[9] = STONE;
        assertEquals(3, built(resized, "stone"));
        assertEquals(1, resized.countBefore(Set.of("stone")));
    }
}
