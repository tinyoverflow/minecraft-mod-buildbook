package me.tinyoverflow.buildbook.count;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;

/** A block that is not the planned one, or that is placed the wrong way around. */
public record Mistake(BlockState placed, BlockState wanted, boolean turned) implements Problem {
    /** The properties that can be explained, in the order in which they matter. */
    private static final List<String> EXPLAINED = List.of("face", "attachment", "hanging", "half", "part", "type", "vertical_direction", "axis", "facing", "orientation", "rotation", "shape", "hinge", "note");
    /** Clockwise, in the order of banners and signs. */
    private static final List<String> WINDS = List.of("south", "south_southwest", "southwest", "west_southwest", "west", "west_northwest", "northwest", "north_northwest",
        "north", "north_northeast", "northeast", "east_northeast", "east", "east_southeast", "southeast", "south_southeast");

    /** The names of how something is and how it should be, for example north and east. There can be several, like the sides of a vine. */
    public record Way(List<String> placed, List<String> wanted) {}

    /** The notes of a note block, from 0 to 24. */
    public record Tuning(int placed, int wanted) {
        /** How often it has to be used. After the highest note comes the lowest one again. */
        public int getClicks() { return Math.floorMod(wanted - placed, BlockStateProperties.NOTE.getPossibleValues().size()); }
    }

    /** Null if there is none, or if the same block already has a mistake somewhere else, like the lower half of a door. */
    public static Mistake of(BlockState placed, BlockState wanted) {
        return switch (BlockItems.fit(placed, wanted)) {
            case OTHER -> new Mistake(placed, wanted, false);
            case WRONG -> BlockItems.of(wanted).isEmpty() ? null : new Mistake(placed, wanted, isVariant(placed, wanted));
            default -> null;
        };
    }

    /** Not an empty cauldron instead of a full one, which is made out of the same item. */
    private static boolean isVariant(BlockState placed, BlockState wanted) {
        return placed.getBlock() == wanted.getBlock() || onWall(placed) != onWall(wanted) || way(placed, wanted) != null;
    }

    /** The same mistake, but with another note. */
    public Mistake withNote(BlockState now) { return new Mistake(now, wanted, turned); }

    /** Null if it is not about the note of a note block. */
    public Tuning getTuning() {
        return placed.getBlock() == wanted.getBlock() && wanted.hasProperty(BlockStateProperties.NOTE) ? new Tuning(placed.getValue(BlockStateProperties.NOTE), wanted.getValue(BlockStateProperties.NOTE)) : null;
    }

    /** What is different, null if there is no simple word for it. */
    public Way getWay() { return turned ? way(placed, wanted) : null; }

    private static Way way(BlockState placed, BlockState wanted) {
        // Two blocks, but the same item.
        if (onWall(placed) != onWall(wanted)) return new Way(List.of(place(placed)), List.of(place(wanted)));
        for (String name : EXPLAINED) {
            String now = value(placed, name);
            String planned = value(wanted, name);
            if (now != null && planned != null && !now.equals(planned)) return new Way(explain(placed, name, now), explain(wanted, name, planned));
        }
        var sides = BlockItems.sides(placed);
        var planned = BlockItems.sides(wanted);
        return sides.equals(planned) ? null : new Way(sides.stream().map(Direction::getName).toList(), planned.stream().map(Direction::getName).toList());
    }

    private static List<String> explain(BlockState state, String property, String value) {
        return switch (property) {
            case "rotation" -> List.of(WINDS.get((Integer.parseInt(value) + (state.getBlock() instanceof AbstractSkullBlock ? 8 : 0)) % WINDS.size()));
            case "hanging" -> List.of(value.equals("true") ? "ceiling" : "floor");
            // Of a crafter, for example, first where it looks and then where its top is.
            case "orientation" -> List.of(value.split("_"));
            default -> List.of(value);
        };
    }

    private static boolean onWall(BlockState state) { return id(state).contains("wall_"); }

    private static String place(BlockState state) {
        if (onWall(state)) return "wall";
        return id(state).endsWith("hanging_sign") ? "ceiling" : "floor";
    }

    private static String id(BlockState state) { return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath(); }

    private static String value(BlockState state, String name) {
        for (Property<?> it : state.getProperties()) if (it.getName().equals(name)) return value(state, it);
        return null;
    }

    private static <T extends Comparable<T>> String value(BlockState state, Property<T> property) { return property.getName(state.getValue(property)); }
}
