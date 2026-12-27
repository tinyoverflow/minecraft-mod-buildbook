package me.tinyoverflow.buildbook.core;

/** Blocks between two corners, both of them included. */
public record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    /** In any order. */
    public static Box between(int ax, int ay, int az, int bx, int by, int bz) {
        return new Box(Math.min(ax, bx), Math.min(ay, by), Math.min(az, bz), Math.max(ax, bx), Math.max(ay, by), Math.max(az, bz));
    }

    public int width() { return maxX - minX + 1; }
    public int height() { return maxY - minY + 1; }
    public int depth() { return maxZ - minZ + 1; }

    public boolean contains(int x, int y, int z) {
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    /** Whether some of it is in this section of 16 x 16 x 16 blocks. */
    public boolean touches(int sectionX, int sectionY, int sectionZ) {
        return sectionX >= minX >> 4 && sectionX <= maxX >> 4 && sectionY >= minY >> 4 && sectionY <= maxY >> 4 && sectionZ >= minZ >> 4 && sectionZ <= maxZ >> 4;
    }
}
