package me.tinyoverflow.buildbook.schematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.bookbinder.api.selection.Placement;
import org.junit.jupiter.api.Test;

class LayoutTest {
    /** 5 wide and 3 deep. */
    private static final Placement PLACE = new Placement(new BlockBox(10, 64, 20, 11, 65, 22), new BlockBox(10, 64, 20, 14, 67, 22), 0);

    @Test
    void thereAndBack() {
        for (int turns = 0; turns < 4; turns++) {
            var layout = new Layout(5, 3, PLACE.turned(turns));
            var box = layout.placement().box();
            int left = 0;
            for (int x = 0; x < 5; x++) for (int z = 0; z < 3; z++) {
                int worldX = layout.worldX(x, z);
                int worldZ = layout.worldZ(x, z);
                assertEquals(x, layout.localX(worldX, worldZ));
                assertEquals(z, layout.localZ(worldX, worldZ));
                // What was cut off stays the same when it is turned.
                assertEquals(x < 2, box.contains(worldX, 64, worldZ));
                if (box.contains(worldX, 64, worldZ)) left++;
            }
            assertEquals(6, left);
            assertEquals(new BlockBox(0, 0, 0, 1, 1, 2), layout.localBox());
        }
    }

    @Test
    void anotherSizeDoesNotFit() {
        var schematic = new Schematic(5, 4, 3);
        assertEquals(new Layout(5, 3, PLACE), Layout.of(schematic, PLACE));
        assertEquals(1, Layout.of(schematic, PLACE.turned(1)).placement().turns());
        assertNull(Layout.of(new Schematic(3, 4, 5), PLACE));
    }
}
