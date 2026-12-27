package me.tinyoverflow.buildbook;

import java.util.Map;
import java.util.stream.Collectors;
import me.tinyoverflow.bookbinder.api.BookToast;
import me.tinyoverflow.bookbinder.api.Toasts;
import me.tinyoverflow.buildbook.compat.Stock;
import me.tinyoverflow.buildbook.count.Carried;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** While it is on, everything the active project still needs is highlighted: the containers in the world and the slots inside of them. */
public final class Fetching {
    private static final int BORDER = 0xff5fd08a;
    private static final int FILL = 0x805fd08a;
    private static final int MAX_NAMES = 3;

    private static boolean active;
    private static Map<Item, Long> wanted = Map.of();

    private Fetching() {}

    public static boolean isActive() { return active; }

    public static void toggle() {
        if (active) {
            stop();
            show(Component.translatable("buildbook.fetch.off"), Component.empty());
            return;
        }
        wanted = Progress.toFetch(Session.getNotebook().getActive());
        if (wanted.isEmpty()) {
            show(Component.translatable("buildbook.fetch.nothing"), Component.translatable("buildbook.fetch.nothing.text"));
            return;
        }
        active = true;
        if (!Stock.isAvailable()) {
            show(Component.translatable("buildbook.fetch.on"), Component.translatable("buildbook.fetch.on.text"));
            return;
        }
        var fetched = Stock.fetch(wanted);
        Component title = switch (fetched.containers()) {
            case 0 -> Component.translatable("buildbook.fetch.none");
            case 1 -> Component.translatable("buildbook.fetch.one");
            default -> Component.translatable("buildbook.fetch.marked", fetched.containers());
        };
        show(title, fetched.missing().isEmpty() ? Component.translatable("buildbook.fetch.complete") : Component.translatable("buildbook.fetch.missing", names(fetched.missing())));
    }

    private static String names(Map<Item, Long> items) {
        String names = items.entrySet().stream().sorted(Map.Entry.<Item, Long>comparingByValue().reversed()).limit(MAX_NAMES)
            .map(it -> new ItemStack(it.getKey()).getHoverName().getString()).collect(Collectors.joining(", "));
        return items.size() > MAX_NAMES ? names + " …" : names;
    }

    private static void show(Component title, Component text) {
        Toasts.show(BookToast.of(Buildbook.ID, title).text(text).icon(Items.CHEST).id("fetch"));
    }

    static void stop() {
        if (active) Stock.clearHighlights();
        active = false;
        wanted = Map.of();
    }

    static void tick() {
        if (!active) return;
        wanted = Progress.toFetch(Session.getNotebook().getActive());
        if (wanted.isEmpty()) stop();
    }

    /** Below the item, so it can still be recognized. */
    public static void drawSlot(GuiGraphicsExtractor g, Slot slot) {
        var player = Minecraft.getInstance().player;
        if (!active || player == null || !slot.hasItem() || slot.container == player.getInventory()) return;
        boolean itself = wanted.containsKey(slot.getItem().getItem());
        if (!itself && Carried.of(slot.getItem()).keySet().stream().noneMatch(wanted::containsKey)) return;
        int x = slot.x;
        int y = slot.y;
        // A shulker box or bundle only has something in it, so it stays empty.
        if (itself) g.fill(x, y, x + 16, y + 16, FILL);
        g.fill(x - 1, y - 1, x + 17, y, BORDER);
        g.fill(x - 1, y + 16, x + 17, y + 17, BORDER);
        g.fill(x - 1, y, x, y + 16, BORDER);
        g.fill(x + 16, y, x + 17, y + 16, BORDER);
    }
}
