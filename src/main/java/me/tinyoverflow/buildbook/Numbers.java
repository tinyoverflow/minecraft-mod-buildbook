package me.tinyoverflow.buildbook;

import java.text.NumberFormat;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Amounts as the player writes them. */
public final class Numbers {
    private Numbers() {}

    /** With separators, in the language of the game. */
    public static String format(long number) {
        return NumberFormat.getIntegerInstance(Locale.forLanguageTag(Minecraft.getInstance().getLanguageManager().getSelected().replace('_', '-'))).format(number);
    }

    /** How many slots that is. */
    public static Component stacks(String item, int count) {
        int size = ItemIds.stackSize(item);
        if (size == 1 || count < size) return Component.translatable("buildbook.single", format(count));
        int stacks = count / size;
        var text = stacks == 1 ? Component.translatable("buildbook.stack") : Component.translatable("buildbook.stacks", format(stacks));
        return count % size == 0 ? text : text.append(" + " + count % size);
    }
}
