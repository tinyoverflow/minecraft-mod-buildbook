package me.tinyoverflow.buildbook.schematic;

import it.unimi.dsi.fastutil.shorts.Short2IntMap;
import it.unimi.dsi.fastutil.shorts.Short2IntOpenHashMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.HangingMossBlock;
import net.minecraft.world.level.block.HangingRootsBlock;
import net.minecraft.world.level.block.SporeBlossomBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WeepingVinesBlock;
import net.minecraft.world.level.block.WeepingVinesPlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * In which order a schematic is built, from the bottom to the top. A layer is the height of a block, with two exceptions:
 * what hangs on something can only be placed together with that, and the upper half of a door is there as soon as the lower one is.
 */
public final class Layers {
    /** Above every layer. */
    public static final int ALL = Integer.MAX_VALUE;
    public static final Layers PLAIN = new Layers(Map.of());

    /** Only the exceptions. The keys are those of {@link SectionPos#asLong}. */
    private final Map<Long, Short2IntMap> others;

    private Layers(Map<Long, Short2IntMap> others) {
        this.others = others;
    }

    /** @param box what is left of the schematic */
    public static Layers of(Schematic schematic, BlockBox box) {
        var special = new HashSet<BlockState>();
        for (BlockState it : schematic.getPalette()) if (isUpperHalf(it) || alwaysHangs(it) || isChain(it) || it.getBlock() instanceof VineBlock) special.add(it);
        if (special.isEmpty()) return PLAIN;
        return new Building(schematic, box, special).run();
    }

    public int of(int x, int y, int z) {
        if (others.isEmpty()) return y;
        var section = others.get(SectionPos.asLong(x >> 4, y >> 4, z >> 4));
        return section == null ? y : section.getOrDefault(index(x, y, z), y);
    }

    /** Whether something in this section belongs to another layer than its own height. */
    public boolean hasOthers(long section) { return others.containsKey(section); }

    private static short index(int x, int y, int z) { return (short) ((y & 15) << 8 | (z & 15) << 4 | x & 15); }

    private static boolean isUpperHalf(BlockState state) {
        return state.getOptionalValue(BlockStateProperties.DOUBLE_BLOCK_HALF).orElse(null) == DoubleBlockHalf.UPPER;
    }

    private static boolean isChain(BlockState state) {
        return state.getBlock() instanceof ChainBlock && state.getValue(BlockStateProperties.AXIS) == Direction.Axis.Y;
    }

    private static boolean alwaysHangs(BlockState state) {
        return state.getOptionalValue(BlockStateProperties.HANGING).orElse(false)
            || state.getOptionalValue(BlockStateProperties.ATTACH_FACE).orElse(null) == AttachFace.CEILING
            || state.getOptionalValue(BlockStateProperties.BELL_ATTACHMENT).orElse(null) == BellAttachType.CEILING
            || state.getOptionalValue(BlockStateProperties.VERTICAL_DIRECTION).orElse(null) == Direction.DOWN
            || switch (state.getBlock()) {
                case CeilingHangingSignBlock it -> true;
                case SporeBlossomBlock it -> true;
                case HangingRootsBlock it -> true;
                case HangingMossBlock it -> true;
                case WeepingVinesBlock it -> true;
                case WeepingVinesPlantBlock it -> true;
                case CaveVines it -> true;
                default -> false;
            };
    }

    private record Building(Schematic schematic, BlockBox box, Set<BlockState> special) {
        private BlockState get(int x, int y, int z) {
            return box.contains(x, y, z) ? schematic.get(x, y, z) : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        }

        private Layers run() {
            var others = new HashMap<Long, Short2IntMap>();
            for (long section : schematic.getSections()) {
                var start = SectionPos.of(section).origin();
                for (BlockPos pos : BlockPos.betweenClosed(start, start.offset(15, 15, 15))) {
                    int x = pos.getX();
                    int y = pos.getY();
                    int z = pos.getZ();
                    BlockState state = get(x, y, z);
                    if (!special.contains(state)) continue;
                    int layer = layer(state, x, y, z);
                    if (layer != y) others.computeIfAbsent(section, it -> new Short2IntOpenHashMap()).put(index(x, y, z), layer);
                }
            }
            return others.isEmpty() ? PLAIN : new Layers(others);
        }

        private int layer(BlockState state, int x, int y, int z) {
            if (isUpperHalf(state)) return get(x, y - 1, z).getBlock() == state.getBlock() ? y - 1 : y;
            int top = y;
            while (hangs(get(x, top, z), x, top, z)) top++;
            // Without anything above, something else has to hold it.
            return get(x, top, z).isAir() ? y : top;
        }

        private boolean hangs(BlockState state, int x, int y, int z) {
            if (alwaysHangs(state)) return true;
            if (state.getBlock() instanceof VineBlock) return get(x, y + 1, z).getBlock() instanceof VineBlock && !isHeld(state, x, y, z);
            if (!isChain(state)) return false;
            // A chain can also stand on something, or be next to it.
            int low = y;
            while (low >= box.minY() && isChain(get(x, low, z))) {
                for (Direction it : Direction.Plane.HORIZONTAL) if (!get(x + it.getStepX(), low, z + it.getStepZ()).isAir()) return false;
                low--;
            }
            return low >= box.minY() && (get(x, low, z).isAir() || alwaysHangs(get(x, low, z)));
        }

        /** Whether a vine grows on something next to it. */
        private boolean isHeld(BlockState vine, int x, int y, int z) {
            for (Direction it : Direction.Plane.HORIZONTAL) {
                if (vine.getValue(VineBlock.getPropertyForFace(it)) && !get(x + it.getStepX(), y, z + it.getStepZ()).isAir()) return true;
            }
            return false;
        }
    }
}
