package me.tinyoverflow.buildbook.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class HandleTest {
    private static final Box BOX = new Box(0, 0, 0, 4, 4, 4);

    @Test
    void eightCornersAndSixSides() {
        assertEquals(14, Handle.ALL.size());
        assertEquals(8, Handle.ALL.stream().filter(Handle::isCorner).count());
    }

    @Test
    void onlyItsOwnPartMoves() {
        assertEquals(new Box(0, 0, 0, 4, 6, 4), new Handle(0, 1, 0).move(BOX, 9, 2, 9));
        assertEquals(new Box(-2, 0, 0, 4, 4, 7), new Handle(-1, 1, 1).move(BOX, -2, 0, 3));
    }

    @Test
    void oneBlockIsLeft() {
        assertEquals(new Box(0, 0, 0, 0, 4, 4), new Handle(1, 0, 0).move(BOX, -20, 0, 0));
        assertEquals(new Box(4, 0, 0, 4, 4, 4), new Handle(-1, 0, 0).move(BOX, 20, 0, 0));
    }

    @Test
    void theWheelMovesSidesOutwardsAndCornersUp() {
        assertEquals(new Box(-1, 0, 0, 4, 4, 4), new Handle(-1, 0, 0).step(BOX, 1));
        assertEquals(new Box(0, 1, 0, 4, 4, 4), new Handle(1, -1, 1).step(BOX, 1));
    }
}
