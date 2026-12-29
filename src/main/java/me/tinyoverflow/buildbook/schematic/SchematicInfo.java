package me.tinyoverflow.buildbook.schematic;

import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import me.tinyoverflow.buildbook.count.BlockItems;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What the player wants to know before they build something.
 *
 * @param blocks without air
 * @param materials the items that are needed, most of them first
 * @param front the side with the entrance, or null
 */
public record SchematicInfo(int width, int height, int depth, long blocks, List<Material> materials, Direction front) {
    /** @param item its id */
    public record Material(String item, int count) {}

    /** Takes a moment, so better not while drawing. */
    public static SchematicInfo of(Schematic schematic) {
        var states = new IdentityHashMap<BlockState, int[]>();
        long blocks = 0;
        for (long section : schematic.getSections()) {
            int left = SectionPos.x(section) * 16;
            int bottom = SectionPos.y(section) * 16;
            int front = SectionPos.z(section) * 16;
            for (int y = bottom; y < Math.min(bottom + 16, schematic.getHeight()); y++)
                for (int z = front; z < Math.min(front + 16, schematic.getDepth()); z++)
                    for (int x = left; x < Math.min(left + 16, schematic.getWidth()); x++) {
                        var state = schematic.get(x, y, z);
                        if (state.isAir()) continue;
                        blocks++;
                        states.computeIfAbsent(state, it -> new int[1])[0]++;
                    }
        }
        var items = new HashMap<String, Integer>();
        states.forEach((state, count) -> BlockItems.of(state).items().forEach((item, each) -> items.merge(item, each * count[0], Integer::sum)));
        for (Fitting it : schematic.getFittings()) it.items().items().forEach((item, count) -> items.merge(item, count, Integer::sum));
        var materials = items.entrySet().stream().map(it -> new Material(it.getKey(), it.getValue()))
            .sorted(Comparator.comparingInt(Material::count).reversed().thenComparing(Material::item)).toList();
        return new SchematicInfo(schematic.getWidth(), schematic.getHeight(), schematic.getDepth(), blocks, materials, Front.of(schematic));
    }
}
