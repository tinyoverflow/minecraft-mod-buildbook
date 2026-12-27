package me.tinyoverflow.buildbook.count;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import me.tinyoverflow.buildbook.ItemIds;
import me.tinyoverflow.buildbook.core.Contents;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.core.Tally;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.WeatheringCopper;

/** Blocks that turn into others after they were placed: copper gets old or waxed, and grass grows on dirt or dies below a floor. */
public final class Aging {
    private static final Set<String> GROUND = Set.of("minecraft:dirt", "minecraft:grass_block", "minecraft:mycelium", "minecraft:podzol");
    private static final Map<String, String> FRESH = new ConcurrentHashMap<>();

    private Aging() {}

    /** The new and unwaxed copper it was once, or the item itself. */
    static String fresh(String item) {
        return FRESH.computeIfAbsent(item, it -> {
            Block block = Block.byItem(ItemIds.find(it));
            Block unwaxed = HoneycombItem.WAX_OFF_BY_BLOCK.get().getOrDefault(block, block);
            Item first = WeatheringCopper.getFirst(unwaxed).asItem();
            return unwaxed instanceof WeatheringCopper ? ItemIds.of(first) : it;
        });
    }

    /** Whether it is the same block, which only looks different by now. */
    public static boolean isSame(Contents before, Contents now) {
        if (before.items().size() != 1 || now.items().size() != 1) return false;
        var old = before.items().entrySet().iterator().next();
        var here = now.items().entrySet().iterator().next();
        return old.getValue().equals(here.getValue())
            && (GROUND.contains(old.getKey()) && GROUND.contains(here.getKey()) || fresh(old.getKey()).equals(fresh(here.getKey())));
    }

    /** How many are built. Old copper counts for what the project needs, unless the project needs the old one as well. */
    public static int built(Project project, String item, Tally tally) {
        int built = tally.get(item).built();
        String fresh = fresh(item);
        for (var entry : tally.getCounts().entrySet()) {
            String other = entry.getKey();
            if (other.equals(item) || !fresh(other).equals(fresh) || project.find(other).isPresent()) continue;
            // Only for one of them if there are several.
            String first = project.getMaterials().stream().map(it -> it.getItem()).filter(it -> fresh(it).equals(fresh)).findFirst().orElse(item);
            if (first.equals(item)) built += entry.getValue().built();
        }
        return built;
    }
}
