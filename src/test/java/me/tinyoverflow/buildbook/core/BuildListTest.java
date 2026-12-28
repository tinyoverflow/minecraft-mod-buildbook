package me.tinyoverflow.buildbook.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class BuildListTest {
    private static final List<String> OPEN = List.of("a", "b", "c", "d");

    @Test
    void theHotbarComesFirst() {
        assertEquals(new BuildList(List.of("d", "b", "a"), 1), BuildList.of(OPEN, List.of("sword", "d", "b", "d"), null, 3));
    }

    @Test
    void whatIsHeldIsAlwaysThere() {
        // Finished, or not needed at all.
        assertEquals(new BuildList(List.of("c", "x", "a"), 2), BuildList.of(OPEN, List.of("c", "x", "y"), "x", 3));
        assertEquals(new BuildList(List.of("x"), 0), BuildList.of(List.of(), List.of("x"), "x", 3));
    }

    @Test
    void theHotbarIsNeverCutOff() {
        assertEquals(new BuildList(List.of("d", "c", "b"), 1), BuildList.of(OPEN, List.of("d", "c", "b"), "d", 2));
    }
}
