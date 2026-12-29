package me.tinyoverflow.buildbook;

import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Amounts as the player writes them. */
public final class Numbers {
    private Numbers() {}

    /** With separators, in the language of the game. */
    public static String format(long number) {
        return NumberFormat.getIntegerInstance(locale()).format(number);
    }

    private static Locale locale() { return Locale.forLanguageTag(Minecraft.getInstance().getLanguageManager().getSelected().replace('_', '-')); }

    /** Short enough for a slot, for example 12k. */
    public static String compact(long number) { return number < 1000 ? format(number) : number < 1_000_000 ? number / 1000 + "k" : number / 1_000_000 + "M"; }

    /** Of a file. */
    public static String size(long bytes) { return bytes < 1 << 20 ? format(Math.max(1, bytes >> 10)) + " KB" : format(bytes >> 20) + " MB"; }

    /** @param time in milliseconds */
    public static String date(long time) {
        return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale()).format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()));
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
