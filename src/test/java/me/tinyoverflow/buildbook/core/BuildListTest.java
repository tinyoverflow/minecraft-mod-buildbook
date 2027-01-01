package me.tinyoverflow.buildbook.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class BuildListTest {
    private static final List<String> OPEN = List.of("a", "b", "c", "d");

    @Test
    void theHotbarComesFirst() {
        assertEquals(new BuildList(List.of("d", "b", "c"), 1), BuildList.of(OPEN, List.of("sword", "d", "b", "d"), List.of("c", "b", "a"), 3));
    }

    @Test
    void onlyWhatIsNeededAndThereIsShown() {
        assertEquals(new BuildList(List.of("c", "a"), 0), BuildList.of(OPEN, List.of("c", "x", "y"), List.of("x", "a", "a"), 3));
        assertEquals(new BuildList(List.of(), 0), BuildList.of(OPEN, List.of("x"), List.of(), 3));
        assertEquals(new BuildList(List.of(), 0), BuildList.of(List.of(), List.of("x"), List.of("a"), 3));
    }

    @Test
    void theHotbarIsNeverCutOff() {
        assertEquals(new BuildList(List.of("d", "c", "b"), 1), BuildList.of(OPEN, List.of("d", "c", "b"), List.of("a", "b"), 2));
    }
}
