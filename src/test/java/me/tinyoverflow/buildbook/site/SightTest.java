package me.tinyoverflow.buildbook.site;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class SightTest {
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private static Sight towards(Vec3 eye, Vec3 place) { return new Sight(eye, place.subtract(eye).normalize()); }

    @Test
    void findsTheHeightOnALine() {
        assertEquals(7, towards(new Vec3(3, 2, 1), new Vec3(10, 7, 10)).along(new Vec3(10, 0, 10), UP), 1e-6);
        assertEquals(-4, towards(new Vec3(3, 2, 1), new Vec3(10, -4, 10)).along(new Vec3(10, 0, 10), UP), 1e-6);
    }

    @Test
    void nothingBehindOrAlongTheLine() {
        assertTrue(Double.isNaN(new Sight(Vec3.ZERO, new Vec3(0, 0, -1)).along(new Vec3(0, 0, 9), UP)));
        assertTrue(Double.isNaN(new Sight(Vec3.ZERO, UP).along(new Vec3(0, 0, 9), UP)));
    }

    @Test
    void neverJumpsFarAway() {
        var eye = new Vec3(0, 5, 0);
        // Almost along the line, which would be 100 blocks away.
        assertEquals(5 + 28, new Sight(eye, new Vec3(.1, 1, 0).normalize()).along(new Vec3(10, 0, 0), UP), 1e-6);
        assertEquals(5 + 28, new Sight(eye, new Vec3(.001, 1, 0).normalize()).around(10).y, 1e-6);
    }

    @Test
    void lookingUpOnlyChangesTheHeight() {
        var eye = new Vec3(0, 5, 0);
        assertEquals(new Vec3(10, 5, 0), new Sight(eye, new Vec3(1, 0, 0)).around(10));
        var up = towards(eye, new Vec3(10, 12, 0)).around(10);
        assertEquals(0, up.distanceTo(new Vec3(10, 12, 0)), 1e-6);
    }

    @Test
    void findsThePlaceAtAHeight() {
        assertEquals(new Vec3(5, 0, 0), new Sight(new Vec3(0, 5, 0), new Vec3(1, -1, 0)).at(0, 50));
        assertNull(new Sight(new Vec3(0, 5, 0), new Vec3(1, 0, 0)).at(0, 50));
        assertNull(new Sight(new Vec3(0, 5, 0), new Vec3(1, 1, 0)).at(0, 50));
    }
}
