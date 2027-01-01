package me.tinyoverflow.buildbook.count;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import me.tinyoverflow.buildbook.core.Contents;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class BlockItemsTest {
    @BeforeAll
    static void start() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static void check(String expected, BlockState state) {
        assertEquals(Contents.parse(expected), BlockItems.of(state), state::toString);
    }

    private static BlockState state(String id) {
        return BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.parse(id)).defaultBlockState();
    }

    @Test
    void blocksBecomeItems() {
        check("", Blocks.AIR.defaultBlockState());
        check("minecraft:stone*1", Blocks.STONE.defaultBlockState());
        check("minecraft:torch*1", Blocks.WALL_TORCH.defaultBlockState());
        check("minecraft:redstone*1", Blocks.REDSTONE_WIRE.defaultBlockState());
        check("minecraft:dirt*1", Blocks.FARMLAND.defaultBlockState());
        check("minecraft:kelp*1", Blocks.KELP_PLANT.defaultBlockState());
        check("minecraft:glow_berries*1", Blocks.CAVE_VINES_PLANT.defaultBlockState());
        check("minecraft:big_dripleaf*1", Blocks.BIG_DRIPLEAF_STEM.defaultBlockState());
        check("minecraft:pumpkin_seeds*1", Blocks.ATTACHED_PUMPKIN_STEM.defaultBlockState());
        check("minecraft:bamboo*1", Blocks.BAMBOO_SAPLING.defaultBlockState());
        check("minecraft:cauldron*1", Blocks.WATER_CAULDRON.defaultBlockState());
        check("minecraft:cake*1,minecraft:red_candle*1", state("minecraft:red_candle_cake"));
        check("minecraft:flower_pot*1,minecraft:poppy*1", Blocks.POTTED_POPPY.defaultBlockState());
        check("minecraft:flower_pot*1", Blocks.FLOWER_POT.defaultBlockState());
        check("", Blocks.PISTON_HEAD.defaultBlockState());
    }

    @Test
    void liquidsAreBuckets() {
        BlockState water = Blocks.WATER.defaultBlockState();
        check("minecraft:water_bucket*1", water);
        check("", water.setValue(LiquidBlock.LEVEL, 3));
        check("minecraft:lava_bucket*1", Blocks.LAVA.defaultBlockState());
        check("minecraft:water_bucket*1", Blocks.BUBBLE_COLUMN.defaultBlockState());
        BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState();
        BlockState wet = stairs.setValue(BlockStateProperties.WATERLOGGED, true);
        check("minecraft:oak_stairs*1,minecraft:water_bucket*1", wet);
        match("minecraft:oak_stairs*1", false, stairs, wet);
        match("minecraft:water_bucket*1", false, water, wet);
        match("", false, water.setValue(LiquidBlock.LEVEL, 3), water);
        match("minecraft:water_bucket*1", false, Blocks.BUBBLE_COLUMN.defaultBlockState(), water);
    }

    @Test
    void amountsAndHalves() {
        BlockState slab = Blocks.STONE_SLAB.defaultBlockState();
        check("minecraft:stone_slab*1", slab);
        check("minecraft:stone_slab*2", slab.setValue(SlabBlock.TYPE, SlabType.DOUBLE));
        check("minecraft:snow*3", Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 3));
        check("minecraft:candle*4", state("minecraft:candle").setValue(BlockStateProperties.CANDLES, 4));
        check("minecraft:glow_lichen*2", Blocks.GLOW_LICHEN.defaultBlockState().setValue(BlockStateProperties.UP, true).setValue(BlockStateProperties.NORTH, true));
        check("minecraft:vine*2", Blocks.VINE.defaultBlockState().setValue(BlockStateProperties.UP, true).setValue(BlockStateProperties.NORTH, true));
        BlockState door = Blocks.OAK_DOOR.defaultBlockState();
        check("minecraft:oak_door*1", door);
        check("", door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        BlockState bed = state("minecraft:red_bed");
        check("minecraft:red_bed*1", bed.setValue(BedBlock.PART, BedPart.FOOT));
        check("", bed.setValue(BedBlock.PART, BedPart.HEAD));
    }

    @Test
    void everyBlockCanBeCounted() {
        for (Block block : BuiltInRegistries.BLOCK) block.getStateDefinition().getPossibleStates().forEach(BlockItems::of);
    }

    private static void wanted(boolean done, BlockState placed, BlockState planned, String... unwanted) {
        var items = java.util.Set.of(unwanted);
        assertEquals(done, BlockItems.isDone(BlockItems.compare(placed, planned), planned, items), placed + " instead of " + planned);
        assertEquals(done, BlockItems.fit(placed, planned, items) == BlockItems.Fit.RIGHT, placed + " looks like " + planned);
    }

    @Test
    void someItemsAreNotWanted() {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState stone = Blocks.STONE.defaultBlockState();
        wanted(false, air, stone);
        wanted(false, air, stone, "minecraft:dirt");
        wanted(true, air, stone, "minecraft:stone");
        // Whatever is there instead.
        wanted(true, Blocks.DIRT.defaultBlockState(), stone, "minecraft:stone");
        BlockState upper = Blocks.TALL_GRASS.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
        assertEquals(BlockItems.Fit.MISSING, BlockItems.fit(air, upper, java.util.Set.of("minecraft:stone")));
        assertEquals(BlockItems.Fit.RIGHT, BlockItems.fit(air, upper, java.util.Set.of("minecraft:tall_grass")));
        BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState();
        BlockState wet = stairs.setValue(BlockStateProperties.WATERLOGGED, true);
        wanted(false, stairs, wet);
        wanted(true, stairs, wet, "minecraft:water_bucket");
        wanted(false, air, wet, "minecraft:water_bucket");
        wanted(false, stairs.setValue(StairBlock.HALF, Half.TOP), wet, "minecraft:water_bucket");
        wanted(true, Blocks.FLOWER_POT.defaultBlockState(), Blocks.POTTED_POPPY.defaultBlockState(), "minecraft:poppy");
        wanted(true, air, Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 3), "minecraft:water_bucket");
    }

    private static void match(String contents, boolean wrong, BlockState placed, BlockState planned) {
        var match = BlockItems.compare(placed, planned);
        assertEquals(Contents.parse(contents), match.contents());
        assertEquals(wrong, match.wrong(), placed + " instead of " + planned);
    }

    @Test
    void comparesWithThePlan() {
        BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState();
        match("minecraft:oak_stairs*1", false, stairs, stairs);
        match("minecraft:oak_stairs*1", true, stairs.setValue(StairBlock.FACING, Direction.EAST), stairs.setValue(StairBlock.FACING, Direction.WEST));
        match("minecraft:oak_stairs*1", true, stairs.setValue(StairBlock.HALF, Half.TOP), stairs);
        match("minecraft:oak_stairs*1", false, stairs.setValue(StairBlock.SHAPE, StairsShape.INNER_LEFT).setValue(BlockStateProperties.WATERLOGGED, true), stairs);
        match("", false, Blocks.STONE.defaultBlockState(), stairs);
        match("", false, stairs, Blocks.AIR.defaultBlockState());
        BlockState door = Blocks.OAK_DOOR.defaultBlockState();
        match("minecraft:oak_door*1", false, door.setValue(DoorBlock.OPEN, true), door);
        match("minecraft:torch*1", true, Blocks.WALL_TORCH.defaultBlockState(), Blocks.TORCH.defaultBlockState());
        BlockState slab = Blocks.STONE_SLAB.defaultBlockState();
        match("minecraft:stone_slab*1", false, slab, slab.setValue(SlabBlock.TYPE, SlabType.DOUBLE));
        match("minecraft:stone_slab*1", true, slab.setValue(SlabBlock.TYPE, SlabType.TOP), slab);
        match("minecraft:flower_pot*1", false, Blocks.FLOWER_POT.defaultBlockState(), Blocks.POTTED_POPPY.defaultBlockState());
        BlockState chest = Blocks.CHEST.defaultBlockState();
        match("minecraft:chest*1", false, chest, chest.setValue(ChestBlock.TYPE, ChestType.LEFT));
        BlockState bed = state("minecraft:red_bed");
        match("minecraft:red_bed*1", true, bed.setValue(BedBlock.PART, BedPart.HEAD), bed.setValue(BedBlock.PART, BedPart.FOOT));
    }

    @Test
    void railsAndVinesHaveADirectionToo() {
        BlockState rail = Blocks.RAIL.defaultBlockState();
        match("minecraft:rail*1", true, rail.setValue(RailBlock.SHAPE, RailShape.EAST_WEST), rail.setValue(RailBlock.SHAPE, RailShape.NORTH_SOUTH));
        // It bends on its own as soon as its neighbors are there.
        match("minecraft:rail*1", false, rail.setValue(RailBlock.SHAPE, RailShape.EAST_WEST), rail.setValue(RailBlock.SHAPE, RailShape.SOUTH_EAST));
        BlockState vine = Blocks.VINE.defaultBlockState();
        BlockState north = vine.setValue(BlockStateProperties.NORTH, true);
        match("minecraft:vine*1", true, vine.setValue(BlockStateProperties.EAST, true), north);
        match("minecraft:vine*1", false, north.setValue(BlockStateProperties.EAST, true), north);
        match("minecraft:vine*1", false, north, north.setValue(BlockStateProperties.EAST, true));
        BlockState lichen = Blocks.GLOW_LICHEN.defaultBlockState();
        match("minecraft:glow_lichen*1", true, lichen.setValue(BlockStateProperties.UP, true), lichen.setValue(BlockStateProperties.DOWN, true));
    }

    @Test
    void everythingWithADirectionIsChecked() {
        BlockState log = Blocks.OAK_LOG.defaultBlockState();
        assertEquals(BlockItems.Fit.WRONG, BlockItems.fit(log.setValue(BlockStateProperties.AXIS, Direction.Axis.X), log));
        assertEquals(BlockItems.Fit.RIGHT, BlockItems.fit(log, log));
        assertEquals(BlockItems.Fit.OTHER, BlockItems.fit(Blocks.STONE.defaultBlockState(), log));
        assertEquals(BlockItems.Fit.MISSING, BlockItems.fit(Blocks.SHORT_GRASS.defaultBlockState(), log));
        assertEquals(BlockItems.Fit.MISSING, BlockItems.fit(Blocks.WATER.defaultBlockState(), log));
        assertEquals(BlockItems.Fit.MISSING, BlockItems.fit(Blocks.AIR.defaultBlockState(), log));
        // The upper half needs no item, but it is turned too.
        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
        assertEquals(BlockItems.Fit.WRONG, BlockItems.fit(door.setValue(DoorBlock.FACING, Direction.SOUTH), door.setValue(DoorBlock.FACING, Direction.NORTH)));
        assertEquals(BlockItems.Fit.RIGHT, BlockItems.fit(door.setValue(DoorBlock.OPEN, true), door));
        BlockState water = Blocks.WATER.defaultBlockState();
        assertEquals(BlockItems.Fit.RIGHT, BlockItems.fit(water.setValue(LiquidBlock.LEVEL, 2), water.setValue(LiquidBlock.LEVEL, 3)));
        BlockState slab = Blocks.STONE_SLAB.defaultBlockState();
        assertEquals(BlockItems.Fit.MISSING, BlockItems.fit(slab, slab.setValue(SlabBlock.TYPE, SlabType.DOUBLE)));
    }
}
