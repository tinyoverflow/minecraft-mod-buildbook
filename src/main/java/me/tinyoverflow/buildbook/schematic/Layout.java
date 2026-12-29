package me.tinyoverflow.buildbook.schematic;

import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.bookbinder.api.selection.Placement;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;

/**
 * Translates between the blocks of a schematic, which start at 0, 0, 0, and where they are in the world.
 *
 * @param width of the schematic, before it is turned
 * @param depth of the schematic, before it is turned
 */
public record Layout(int width, int depth, Placement placement) {
    /** Null if something else has this place, because the file was changed. */
    public static Layout of(Schematic schematic, Placement placement) {
        boolean across = placement.turns() % 2 != 0;
        BlockBox limit = placement.limit();
        if (limit.height() != schematic.getHeight() || limit.width() != (across ? schematic.getDepth() : schematic.getWidth()) || limit.depth() != (across ? schematic.getWidth() : schematic.getDepth())) return null;
        return new Layout(schematic.getWidth(), schematic.getDepth(), placement);
    }

    public Rotation rotation() { return Rotation.values()[placement.turns()]; }

    public int worldX(int x, int z) {
        return placement.limit().minX() + switch (placement.turns()) {
            case 1 -> depth - 1 - z;
            case 2 -> width - 1 - x;
            case 3 -> z;
            default -> x;
        };
    }

    public int worldY(int y) { return placement.limit().minY() + y; }

    public int worldZ(int x, int z) {
        return placement.limit().minZ() + switch (placement.turns()) {
            case 1 -> x;
            case 2 -> depth - 1 - z;
            case 3 -> width - 1 - x;
            default -> z;
        };
    }

    public int localX(int x, int z) {
        int left = x - placement.limit().minX();
        int front = z - placement.limit().minZ();
        return switch (placement.turns()) {
            case 1 -> front;
            case 2 -> width - 1 - left;
            case 3 -> width - 1 - front;
            default -> left;
        };
    }

    public int localY(int y) { return y - placement.limit().minY(); }

    public int localZ(int x, int z) {
        int left = x - placement.limit().minX();
        int front = z - placement.limit().minZ();
        return switch (placement.turns()) {
            case 1 -> depth - 1 - left;
            case 2 -> depth - 1 - front;
            case 3 -> left;
            default -> front;
        };
    }

    /** A place between the blocks. */
    Vec3 world(Vec3 at) {
        BlockBox limit = placement.limit();
        var turned = switch (placement.turns()) {
            case 1 -> new Vec3(depth - at.z, at.y, at.x);
            case 2 -> new Vec3(width - at.x, at.y, depth - at.z);
            case 3 -> new Vec3(at.z, at.y, width - at.x);
            default -> at;
        };
        return turned.add(limit.minX(), limit.minY(), limit.minZ());
    }

    /** What is left of the schematic after something was cut off. */
    public BlockBox localBox() {
        BlockBox box = placement.box();
        return BlockBox.between(localX(box.minX(), box.minZ()), localY(box.minY()), localZ(box.minX(), box.minZ()), localX(box.maxX(), box.maxZ()), localY(box.maxY()), localZ(box.maxX(), box.maxZ()));
    }
}
