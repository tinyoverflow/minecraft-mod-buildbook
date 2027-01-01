package me.tinyoverflow.buildbook.count;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import me.tinyoverflow.buildbook.ItemIds;
import me.tinyoverflow.buildbook.core.Contents;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Which items the player needs for a block. */
public final class BlockItems {
    /** Several of the same item in one block. */
    private static final List<IntegerProperty> AMOUNTS = List.of(BlockStateProperties.CANDLES, BlockStateProperties.PICKLES, BlockStateProperties.EGGS,
        BlockStateProperties.LAYERS, BlockStateProperties.FLOWER_AMOUNT, BlockStateProperties.SEGMENT_AMOUNT);
    /** What the player decides while placing. Everything else can change later, like an open door. */
    private static final Set<String> DIRECTIONS = Set.of("facing", "axis", "half", "type", "face", "hinge", "rotation", "orientation", "attachment", "vertical_direction", "hanging");
    /** The same bucket can be filled again and again. */
    public static final String WATER = "minecraft:water_bucket";
    private static final Map<BlockState, Contents> KNOWN = new ConcurrentHashMap<>();

    /** @param contents what of the plan is there
     *  @param wrong whether it is placed the wrong way around */
    public record Match(Contents contents, boolean wrong) {
        private static final Match NONE = new Match(Contents.NOTHING, false);
    }

    /**
     * Whether a block is the planned one. Something on the way there is missing too, like half of a double slab.
     * WRONG is placed the wrong way around, and OTHER is a block that has to go first.
     */
    public enum Fit { MISSING, OTHER, WRONG, RIGHT }

    /** Whether a note block has to have the planned note. */
    private static volatile boolean tuned = true;

    private BlockItems() {}

    /** Returns whether that is new. Everything has to be compared again then. */
    public static boolean setTuned(boolean now) {
        boolean changed = tuned != now;
        tuned = now;
        return changed;
    }

    /** Whether it is the planned note block, but with another note. What it sounds like depends on the block below. */
    static boolean isOutOfTune(BlockState placed, BlockState planned) {
        return tuned && placed.getBlock() == planned.getBlock() && planned.hasProperty(BlockStateProperties.NOTE)
            && !placed.getValue(BlockStateProperties.NOTE).equals(planned.getValue(BlockStateProperties.NOTE));
    }

    /** Doors and beds have two blocks but are only counted once. */
    public static Contents of(BlockState state) {
        return state.isAir() ? Contents.NOTHING : KNOWN.computeIfAbsent(state, BlockItems::find);
    }

    private static Contents find(BlockState state) {
        if (isSecondPart(state)) return Contents.NOTHING;
        if (isLiquid(state)) return state.getFluidState().isSource() ? Contents.of(id(state.getFluidState().getType().getBucket()), 1) : Contents.NOTHING;
        Contents dry = findDry(state);
        if (!state.getValueOrElse(BlockStateProperties.WATERLOGGED, false)) return dry;
        var items = new HashMap<>(dry.items());
        items.merge(WATER, 1, Integer::sum);
        return new Contents(items);
    }

    /** Water flows on its own from where it was poured. */
    private static boolean isLiquid(BlockState state) {
        return state.getBlock() instanceof LiquidBlock || state.is(Blocks.BUBBLE_COLUMN);
    }

    private static Contents findDry(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof FlowerPotBlock pot && pot.getPotted() != Blocks.AIR) return both(Items.FLOWER_POT, pot.getPotted().asItem());
        if (block instanceof CandleCakeBlock) return both(Items.CAKE, named(block, "_cake", "").asItem());
        Item item = item(block);
        return item == Items.AIR ? Contents.NOTHING : Contents.of(id(item), amount(state));
    }

    private static Contents both(Item first, Item second) {
        var items = new HashMap<>(Map.of(id(first), 1));
        if (second != Items.AIR) items.merge(id(second), 1, Integer::sum);
        return new Contents(items);
    }

    private static String id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    private static Item item(Block block) {
        // The player makes them out of dirt.
        if (block == Blocks.FARMLAND || block == Blocks.DIRT_PATH) return Items.DIRT;
        if (block.asItem() != Items.AIR) return block.asItem();
        // The lower parts of plants, for example of kelp and big dripleaves, and stems with a pumpkin.
        for (Block other : List.of(named(block, "_plant", ""), named(block, "_stem", ""), named(block, "attached_", ""), named(block, "_sapling", ""))) {
            if (other != block && other.asItem() != Items.AIR) return other.asItem();
        }
        return Items.AIR;
    }

    /** The block whose id is a little different, air if there is none. */
    private static Block named(Block block, String part, String instead) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(block);
        return BuiltInRegistries.BLOCK.getOptional(id.withPath(id.getPath().replace(part, instead))).orElse(Blocks.AIR);
    }

    private static boolean isSecondPart(BlockState state) {
        return state.getOptionalValue(BlockStateProperties.DOUBLE_BLOCK_HALF).orElse(null) == DoubleBlockHalf.UPPER
            || state.getOptionalValue(BlockStateProperties.BED_PART).orElse(null) == BedPart.HEAD;
    }

    private static int amount(BlockState state) {
        if (state.getOptionalValue(BlockStateProperties.SLAB_TYPE).orElse(null) == SlabType.DOUBLE) return 2;
        for (IntegerProperty property : AMOUNTS) if (state.hasProperty(property)) return state.getValue(property);
        if (state.getBlock() instanceof MultifaceBlock) return Math.max(1, MultifaceBlock.availableFaces(state).size());
        if (state.getBlock() instanceof VineBlock) {
            return Math.max(1, (int) Direction.stream().filter(VineBlock.PROPERTY_BY_DIRECTION::containsKey).filter(it -> state.getValue(VineBlock.PROPERTY_BY_DIRECTION.get(it))).count());
        }
        return 1;
    }

    /** Compares a block with the one that should be there. */
    public static Match compare(BlockState placed, BlockState planned) {
        Contents wanted = of(planned);
        if (wanted.isEmpty() || placed.isAir()) return Match.NONE;
        if (placed == planned) return new Match(wanted, false);
        // The other half of a bed is where this one should be.
        if (placed.getBlock() == planned.getBlock() && isSecondPart(placed)) return new Match(wanted, true);
        Contents now = of(placed);
        Contents there = Aging.isSame(wanted, now) ? wanted : now.common(wanted);
        // Bubbles come and go.
        if (!there.isEmpty() && isLiquid(placed) && isLiquid(planned)) return new Match(there, false);
        return there.isEmpty() ? Match.NONE : new Match(there, !isSameWay(placed, planned, there.equals(wanted)));
    }

    /** Whether everything of a block is there that is wanted. A dry block instead of one in water can be enough. */
    public static boolean isDone(Match match, BlockState planned, Set<String> unwanted) {
        Contents wanted = of(planned).without(unwanted);
        return wanted.isEmpty() || !match.wrong && match.contents.without(unwanted).equals(wanted);
    }

    /** Whether nothing of a block is wanted. The upper half of a plant has no items, but goes with the lower one. */
    public static boolean isUnwanted(BlockState planned, Set<String> unwanted) {
        if (unwanted.isEmpty()) return false;
        Contents wanted = of(planned);
        return wanted.isEmpty() ? unwanted.contains(id(icon(planned))) : wanted.without(unwanted).isEmpty();
    }

    /** Like below, but it is right as soon as everything is there that is wanted. */
    public static Fit fit(BlockState placed, BlockState planned, Set<String> unwanted) {
        if (isUnwanted(planned, unwanted)) return Fit.RIGHT;
        Fit fit = fit(placed, planned);
        if (fit != Fit.MISSING || unwanted.isEmpty()) return fit;
        return !of(planned).isEmpty() && isDone(compare(placed, planned), planned, unwanted) ? Fit.RIGHT : fit;
    }

    /** Also for blocks without an item, like the upper half of a door. */
    public static Fit fit(BlockState placed, BlockState planned) {
        if (placed == planned) return Fit.RIGHT;
        if (placed.isAir()) return Fit.MISSING;
        Contents wanted = of(planned);
        if (wanted.isEmpty()) {
            if (placed.getBlock() != planned.getBlock()) return isInTheWay(placed, planned) ? Fit.OTHER : Fit.MISSING;
            return isSameWay(placed, planned, true) ? Fit.RIGHT : Fit.WRONG;
        }
        Match match = compare(placed, planned);
        if (match.wrong()) return Fit.WRONG;
        if (match.contents().isEmpty() && isInTheWay(placed, planned)) return Fit.OTHER;
        return match.contents().equals(wanted) ? Fit.RIGHT : Fit.MISSING;
    }

    /** Not grass and water, for example, but lava where there should be water. */
    private static boolean isInTheWay(BlockState placed, BlockState planned) {
        if (!placed.canBeReplaced()) return true;
        var wanted = planned.getFluidState();
        return isLiquid(placed) && !wanted.isEmpty() && !wanted.getType().isSame(placed.getFluidState().getType());
    }

    /** What stands for a block in a picture, air if there is nothing. */
    public static Item icon(BlockState state) {
        if (isLiquid(state)) return state.getFluidState().getType().getBucket();
        if (state.getBlock().asItem() != Items.AIR) return state.getBlock().asItem();
        // The plant says more than its pot.
        return of(state).items().keySet().stream().sorted(Comparator.comparing(it -> it.equals(id(Items.FLOWER_POT)))).map(ItemIds::find).findFirst().orElse(Items.AIR);
    }

    /** The sides that vines and lichen are on. Empty for everything else. */
    static Set<Direction> sides(BlockState state) {
        var sides = EnumSet.noneOf(Direction.class);
        if (state.getBlock() instanceof MultifaceBlock) sides.addAll(MultifaceBlock.availableFaces(state));
        if (state.getBlock() instanceof VineBlock) VineBlock.PROPERTY_BY_DIRECTION.forEach((side, property) -> {
            if (state.getValue(property)) sides.add(side);
        });
        return sides;
    }

    /** Rails bend and climb on their own, depending on their neighbors. Only straight ones are up to the player. */
    private static boolean isCrossing(Object placed, Object planned) {
        return placed == RailShape.NORTH_SOUTH && planned == RailShape.EAST_WEST || placed == RailShape.EAST_WEST && planned == RailShape.NORTH_SOUTH;
    }

    private static boolean isSameWay(BlockState placed, BlockState planned, boolean complete) {
        // A torch on the wall instead of the ground, for example. Pots and candles can still be missing their second item.
        boolean aged = complete && !of(placed).equals(of(planned)) && Aging.isSame(of(planned), of(placed));
        if (placed.getBlock() != planned.getBlock() && !aged) return !complete;
        if (isOutOfTune(placed, planned)) return false;
        var sides = sides(placed);
        var wanted = sides(planned);
        int most = Math.min(sides.size(), wanted.size());
        sides.retainAll(wanted);
        if (sides.size() < most) return false;
        for (Property<?> property : planned.getProperties()) {
            if (placed.hasProperty(property) && isCrossing(placed.getValue(property), planned.getValue(property))) return false;
            if (!DIRECTIONS.contains(property.getName()) || !placed.hasProperty(property) || placed.getValue(property).equals(planned.getValue(property))) continue;
            if (property == BlockStateProperties.SLAB_TYPE && !complete) continue;
            // A large chest needs its other half first.
            if (property == BlockStateProperties.CHEST_TYPE && (placed.getValue(property) == ChestType.SINGLE || planned.getValue(property) == ChestType.SINGLE)) continue;
            return false;
        }
        return true;
    }
}
