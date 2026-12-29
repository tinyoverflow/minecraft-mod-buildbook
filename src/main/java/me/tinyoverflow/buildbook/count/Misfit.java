package me.tinyoverflow.buildbook.count;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * A frame, a painting, an armor stand or a text on a sign that is not as it was planned.
 *
 * @param title what it is about, see the language files
 */
public record Misfit(String title, Side placed, Side wanted) implements Problem {
    public static final String TURNED = "turned";

    public record Side(ItemStack icon, Component text) {}

    @Override
    public boolean turned() { return title.equals(TURNED); }
}
