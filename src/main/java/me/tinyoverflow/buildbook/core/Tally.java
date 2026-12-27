package me.tinyoverflow.buildbook.core;

import java.util.HashMap;
import java.util.Map;

/** How many of each item are built, and how many of those are placed the wrong way around. */
public final class Tally {
    public record Count(int built, int wrong) {
        public static final Count NONE = new Count(0, 0);

        Count plus(Count other) {
            return new Count(built + other.built, wrong + other.wrong);
        }
    }

    private final Map<String, Count> counts = new HashMap<>();

    public Tally add(String item, int built, int wrong) {
        if (built > 0) counts.merge(item, new Count(built, wrong), Count::plus);
        return this;
    }

    public void add(Tally other) {
        other.counts.forEach((item, count) -> counts.merge(item, count, Count::plus));
    }

    public Count get(String item) {
        return counts.getOrDefault(item, Count.NONE);
    }

    public Map<String, Count> getCounts() {
        return Map.copyOf(counts);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Tally tally && tally.counts.equals(counts);
    }

    @Override
    public int hashCode() {
        return counts.hashCode();
    }

    @Override
    public String toString() {
        return counts.toString();
    }
}
