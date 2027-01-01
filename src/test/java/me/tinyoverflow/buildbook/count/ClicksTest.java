package me.tinyoverflow.buildbook.count;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ClicksTest {
    @BeforeAll
    static void start() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void doesNotWaitForTheServer() {
        var clicks = new Clicks(23);
        for (int i = 0; i < 3; i++) assertTrue(clicks.click(23, -1, 1000 + i * 50));
        assertEquals(1, clicks.see(23, 1150));
        // The answers come one after the other.
        assertEquals(1, clicks.see(24, 1200));
        assertEquals(1, clicks.see(1, 1250));
        assertEquals(1, clicks.see(1, 9000));
    }

    @Test
    void forgetsWhatTheServerIgnores() {
        var clicks = new Clicks(5);
        clicks.click(5, -1, 1000);
        assertEquals(6, clicks.see(5, 1500));
        assertEquals(5, clicks.see(5, 4000));
    }

    @Test
    void stopsAtTheRightNote() {
        var clicks = new Clicks(0);
        assertTrue(clicks.click(0, 2, 1000));
        assertTrue(clicks.click(0, 2, 1100));
        for (int i = 2; i < 20; i++) assertFalse(clicks.click(2, 2, 1000 + i * 100));
        // A break changes nothing.
        assertFalse(clicks.click(2, 2, 60_000));
        // Another plan.
        assertTrue(clicks.click(2, 5, 61_000));
        assertEquals(3, clicks.see(2, 61_010));
    }

    @Test
    void aRightNoteStaysAsItIs() {
        assertFalse(new Clicks(7).click(7, 7, 1000));
    }
}
