package me.tinyoverflow.buildbook.core;

import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.bookbinder.api.selection.Placement;

/** Where a project is built. What was seen last stays, also while the player is somewhere else. */
public abstract sealed class Site {
    private Tally total;

    /** How much is built, all parts together. */
    public Tally getTally() {
        if (total == null) total = count();
        return total;
    }

    protected abstract Tally count();

    protected void changed() {
        total = null;
    }

    /** Everything between two corners. */
    public static final class Corners extends Site {
        private final Place place;
        private final BlockBox box;
        private final Map<Long, Section> sections = new HashMap<>();

        public Corners(Place place, BlockBox box) {
            this.place = place;
            this.box = box;
        }

        public Place getPlace() { return place; }
        public BlockBox getBox() { return box; }

        /** The keys are up to the caller. */
        public Map<Long, Section> getSections() { return Map.copyOf(sections); }
        /** Null if nobody was there yet. */
        public Section getSection(long key) { return sections.get(key); }

        public void put(long key, Section section) {
            sections.put(key, section);
            changed();
        }

        /** Call it after a section was updated. */
        public void updated() {
            changed();
        }

        @Override
        protected Tally count() {
            var all = new Tally();
            sections.values().forEach(it -> all.add(it.getTally()));
            return all;
        }
    }

    /**
     * A file with a schematic that was placed with this mod.
     *
     * @param file its path inside of the folder with the schematics
     */
    public record Drawing(String file, Placement placement) {}

    /**
     * What is known about frames, paintings, armor stands and signs.
     *
     * @param right the numbers of those that are as they should be. Not to be changed
     */
    public record Fittings(BitSet right, Tally tally) {
        public static final Fittings NONE = new Fittings(new BitSet(), new Tally());
    }

    /** A schematic in the world. It can also be from another mod. */
    public static final class Plan extends Site {
        private final Place place;
        private final UUID id;
        private String name;
        private Drawing drawing;
        /** The keys are up to the caller. */
        private final Map<Long, Tally> sections = new HashMap<>();
        /** The lowest layer that is not finished yet. */
        private final Map<Long, Integer> open = new HashMap<>();
        private Fittings fittings = Fittings.NONE;
        private int height = ALL;

        /** Every layer can be seen. */
        public static final int ALL = Integer.MAX_VALUE;

        /** @param drawing null if it is from another mod */
        public Plan(Place place, UUID id, String name, Drawing drawing) {
            this.place = place;
            this.id = id;
            this.name = name;
            this.drawing = drawing;
        }

        public Place getPlace() { return place; }
        public UUID getId() { return id; }
        /** What it was called the last time it was there. */
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        /** Null if it is from another mod. */
        public Drawing getDrawing() { return drawing; }
        /** Only if the same file is somewhere else now. */
        public void setDrawing(Drawing drawing) { this.drawing = drawing; }
        public Map<Long, Tally> getSections() { return Map.copyOf(sections); }

        /** Null if nobody was there yet. The largest number means that everything is built. */
        public Integer getOpen(long key) { return open.get(key); }

        /** @param open null if it is not known */
        public void put(long key, Tally tally, Integer open) {
            sections.put(key, tally);
            if (open == null) this.open.remove(key);
            else this.open.put(key, open);
            changed();
        }

        public Fittings getFittings() { return fittings; }

        public void setFittings(Fittings fittings) {
            this.fittings = fittings;
            changed();
        }

        /** How many layers the player wants to see, from the bottom. {@link #ALL} also if the schematic becomes higher. */
        public int getHeight() { return height; }
        public void setHeight(int height) { this.height = Math.max(1, height); }

        /** Forgets everything else, because the schematic is not there anymore. */
        public void retain(java.util.Set<Long> keys) {
            open.keySet().retainAll(keys);
            if (sections.keySet().retainAll(keys)) changed();
        }

        /** The schematic was moved, so nothing of it is known anymore. */
        public void clear() {
            sections.clear();
            open.clear();
            fittings = Fittings.NONE;
            changed();
        }

        @Override
        protected Tally count() {
            var all = new Tally();
            sections.values().forEach(all::add);
            all.add(fittings.tally);
            return all;
        }
    }

    /** A world of a server. Several can have the same dimension, but not the same seed. */
    public record Place(String dimension, long seed) {}
}
