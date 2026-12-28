package me.tinyoverflow.buildbook.core;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What the note shows at the building site: first what is in the hotbar, in the order of its slots, then what else is not built yet.
 *
 * @param more how many did not fit
 */
public record BuildList(List<String> items, int more) {
    /**
     * @param open all materials that are not completely built
     * @param hotbar the items of all slots
     * @param held always there, even if it is finished or not needed. Null if it is not a block
     * @param rows as many are shown, or more if the hotbar has more
     */
    public static BuildList of(List<String> open, List<String> hotbar, String held, int rows) {
        var needed = Set.copyOf(open);
        var items = new LinkedHashSet<String>();
        for (String item : hotbar) if (needed.contains(item) || item.equals(held)) items.add(item);
        if (held != null) items.add(held);
        for (String item : open) if (items.size() < rows) items.add(item);
        return new BuildList(List.copyOf(items), (int) open.stream().filter(it -> !items.contains(it)).count());
    }
}
