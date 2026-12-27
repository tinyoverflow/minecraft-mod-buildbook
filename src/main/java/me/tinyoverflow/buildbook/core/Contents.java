package me.tinyoverflow.buildbook.core;

import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** The items a placed block is made of, for example two slabs or a pot with its flower. Most blocks have one, air has none. */
public record Contents(Map<String, Integer> items) {
    public static final Contents NOTHING = new Contents(Map.of());

    public Contents {
        items = Map.copyOf(items);
    }

    public static Contents of(String item, int count) {
        return count < 1 ? NOTHING : new Contents(Map.of(item, count));
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    public int count(String item) {
        return items.getOrDefault(item, 0);
    }

    /** What is in both of them. */
    public Contents common(Contents other) {
        if (equals(other)) return this;
        var common = new TreeMap<String, Integer>();
        items.forEach((item, count) -> {
            int both = Math.min(count, other.count(item));
            if (both > 0) common.put(item, both);
        });
        return common.isEmpty() ? NOTHING : new Contents(common);
    }

    /** Without everything these items are about. */
    public Contents without(java.util.Set<String> unwanted) {
        if (items.keySet().stream().noneMatch(unwanted::contains)) return this;
        var rest = new TreeMap<>(items);
        rest.keySet().removeAll(unwanted);
        return rest.isEmpty() ? NOTHING : new Contents(rest);
    }

    /** Read it with {@link #parse}. */
    @Override
    public String toString() {
        return new TreeMap<>(items).entrySet().stream().map(it -> it.getKey() + "*" + it.getValue()).collect(Collectors.joining(","));
    }

    public static Contents parse(String text) {
        if (text.isEmpty()) return NOTHING;
        var items = new TreeMap<String, Integer>();
        for (String part : text.split(",")) {
            int star = part.lastIndexOf('*');
            if (star < 1) throw new IllegalArgumentException("Not the contents of a block: " + text);
            items.put(part.substring(0, star), Integer.parseInt(part.substring(star + 1)));
        }
        return new Contents(items);
    }
}
