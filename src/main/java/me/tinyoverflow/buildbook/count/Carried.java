package me.tinyoverflow.buildbook.count;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** What the player has with them, also in shulker boxes and bundles. */
public final class Carried {
    private static final int MAX_DEPTH = 8;

    private Carried() {}

    public static Map<Item, Long> of(Player player) {
        var counts = new HashMap<Item, Long>();
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) add(inventory.getItem(slot), 1, 0, counts);
        add(player.containerMenu.getCarried(), 1, 0, counts);
        return counts;
    }

    /** What is in a stack, including the stack itself. */
    public static Map<Item, Long> of(ItemStack stack) {
        var counts = new HashMap<Item, Long>();
        add(stack, 1, 0, counts);
        return counts;
    }

    private static void add(ItemStack stack, long times, int depth, Map<Item, Long> counts) {
        if (stack.isEmpty()) return;
        long count = stack.getCount() * times;
        counts.merge(stack.getItem(), count, Long::sum);
        if (depth >= MAX_DEPTH) return;
        var container = stack.get(DataComponents.CONTAINER);
        if (container != null) container.nonEmptyItemCopyStream().forEach(it -> add(it, count, depth + 1, counts));
        var bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null) bundle.itemCopies().forEach(it -> add(it, count, depth + 1, counts));
    }
}
