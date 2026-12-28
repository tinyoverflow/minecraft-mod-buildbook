package me.tinyoverflow.buildbook.core;

import java.util.ArrayList;
import java.util.List;

/**
 * A part of a box that can be pulled: a corner, or the middle of a side.
 * Each number is -1 for the lower end, 1 for the upper end, and 0 if the box stays as it is in this direction.
 */
public record Handle(int x, int y, int z) {
    /** The eight corners and the six sides. */
    public static final List<Handle> ALL = all();

    private static List<Handle> all() {
        var all = new ArrayList<Handle>();
        for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
            int directions = Math.abs(x) + Math.abs(y) + Math.abs(z);
            if (directions == 1 || directions == 3) all.add(new Handle(x, y, z));
        }
        return List.copyOf(all);
    }

    public boolean isCorner() { return x != 0 && y != 0 && z != 0; }

    /** The box after this part of it was moved. At least one block is left. */
    public Box move(Box box, int dx, int dy, int dz) {
        return new Box(
            x < 0 ? Math.min(box.minX() + dx, box.maxX()) : box.minX(), y < 0 ? Math.min(box.minY() + dy, box.maxY()) : box.minY(), z < 0 ? Math.min(box.minZ() + dz, box.maxZ()) : box.minZ(),
            x > 0 ? Math.max(box.maxX() + dx, box.minX()) : box.maxX(), y > 0 ? Math.max(box.maxY() + dy, box.minY()) : box.maxY(), z > 0 ? Math.max(box.maxZ() + dz, box.minZ()) : box.maxZ());
    }

    /** One step of the mouse wheel: a side goes outwards, a corner goes up. */
    public Box step(Box box, int steps) {
        return isCorner() ? move(box, 0, steps, 0) : move(box, x * steps, y * steps, z * steps);
    }
}
