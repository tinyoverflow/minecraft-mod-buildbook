package me.tinyoverflow.buildbook.core;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What the note shows at the building site: first what is in the hotbar, in the order of its slots, then what else could be built with.
 *
 * @param more how many did not fit
 */
public record BuildList(List<String> items, int more) {
    /**
     * @param open all materials that are not completely built. Nothing else is shown
     * @param hotbar the items of all slots
     * @param others what comes after that, in this order
     * @param rows as many are shown, or more if the hotbar has more
     */
    public static BuildList of(List<String> open, List<String> hotbar, List<String> others, int rows) {
        var needed = Set.copyOf(open);
        var items = new LinkedHashSet<String>();
        for (String item : hotbar) if (needed.contains(item)) items.add(item);
        var rest = new LinkedHashSet<String>();
        for (String item : others) if (needed.contains(item) && !items.contains(item)) rest.add(item);
        int free = Math.clamp(rows - items.size(), 0, rest.size());
        rest.stream().limit(free).forEach(items::add);
        return new BuildList(List.copyOf(items), rest.size() - free);
    }
}
