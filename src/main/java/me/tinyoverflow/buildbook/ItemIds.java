package me.tinyoverflow.buildbook;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Projects only know the ids of items, because the mod of an item can be missing. */
public final class ItemIds {
    /** The note asks for them all the time. */
    private static final Map<String, Item> KNOWN = new ConcurrentHashMap<>();

    private ItemIds() {}

    public static String of(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    /** Air if the item does not exist. */
    public static Item find(String id) {
        return KNOWN.computeIfAbsent(id, it -> {
            Identifier parsed = Identifier.tryParse(it);
            return parsed == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(parsed).orElse(Items.AIR);
        });
    }

    public static ItemStack icon(String id) {
        Item item = find(id);
        return new ItemStack(item == Items.AIR ? Items.BARRIER : item);
    }

    public static Component name(String id) {
        Item item = find(id);
        return item == Items.AIR ? Component.literal(id) : new ItemStack(item).getHoverName();
    }

    /** How many fit into a slot. */
    public static int stackSize(String id) {
        Item item = find(id);
        return item == Items.AIR ? 64 : item.getDefaultMaxStackSize();
    }
}
