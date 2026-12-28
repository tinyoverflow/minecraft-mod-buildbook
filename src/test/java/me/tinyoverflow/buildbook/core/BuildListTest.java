package me.tinyoverflow.buildbook.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class BuildListTest {
    private static final List<String> OPEN = List.of("a", "b", "c", "d");

    @Test
    void theHotbarComesFirst() {
        assertEquals(new BuildList(List.of("d", "b", "a"), 1), BuildList.of(OPEN, List.of("sword", "d", "b", "d"), 3));
    }

    @Test
    void onlyWhatIsNeededIsThere() {
        assertEquals(new BuildList(List.of("c", "a", "b"), 1), BuildList.of(OPEN, List.of("c", "x", "y"), 3));
        assertEquals(new BuildList(List.of(), 0), BuildList.of(List.of(), List.of("x"), 3));
    }

    @Test
    void theHotbarIsNeverCutOff() {
        assertEquals(new BuildList(List.of("d", "c", "b"), 1), BuildList.of(OPEN, List.of("d", "c", "b"), 2));
    }
}
