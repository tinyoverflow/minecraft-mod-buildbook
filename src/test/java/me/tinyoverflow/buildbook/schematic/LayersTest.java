package me.tinyoverflow.buildbook.schematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import net.minecraft.SharedConstants;
import net.minecraft.core.SectionPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class LayersTest {
    private static final BlockBox ALL = new BlockBox(0, 0, 0, 2, 19, 2);
    private static BlockState stone;
    private static BlockState chain;
    private static BlockState lantern;

    @BeforeAll
    static void start() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        stone = Blocks.STONE.defaultBlockState();
        chain = Blocks.IRON_CHAIN.defaultBlockState();
        lantern = Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true);
    }

    /** From the bottom to the top, in the middle. */
    private static Schematic column(BlockState... states) {
        var schematic = new Schematic(3, 20, 3);
        for (int y = 0; y < states.length; y++) schematic.set(1, y, 1, states[y]);
        return schematic;
    }

    @Test
    void aBlockBelongsToItsHeight() {
        assertEquals(7, Layers.of(column(stone, stone), ALL).of(1, 7, 1));
    }

    @Test
    void whatHangsComesWithWhatHoldsIt() {
        var air = Blocks.AIR.defaultBlockState();
        var layers = Layers.of(column(stone, air, lantern, chain, chain, stone), ALL);
        assertEquals(5, layers.of(1, 2, 1));
        assertEquals(5, layers.of(1, 3, 1));
        assertEquals(5, layers.of(1, 4, 1));
        assertEquals(0, layers.of(1, 0, 1));
        assertTrue(layers.hasOthers(SectionPos.asLong(0, 0, 0)));
        assertFalse(layers.hasOthers(SectionPos.asLong(0, 1, 0)));
    }

    /** Otherwise nobody could ever finish that layer. */
    @Test
    void withoutAnythingAboveItStays() {
        assertEquals(1, Layers.of(column(stone, lantern), ALL).of(1, 1, 1));
        assertEquals(2, Layers.of(column(stone, stone, lantern, stone), new BlockBox(0, 0, 0, 2, 2, 2)).of(1, 2, 1));
    }

    @Test
    void aChainCanStandOnSomething() {
        assertEquals(1, Layers.of(column(stone, chain, stone), ALL).of(1, 1, 1));
        assertEquals(0, Layers.of(column(chain, stone), ALL).of(1, 0, 1));
        var beside = column(stone, Blocks.AIR.defaultBlockState(), chain, stone);
        beside.set(0, 2, 1, stone);
        assertEquals(2, Layers.of(beside, ALL).of(1, 2, 1));
    }

    @Test
    void aDoorIsOneLayer() {
        var door = Blocks.OAK_DOOR.defaultBlockState();
        var layers = Layers.of(column(stone, door, door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER)), ALL);
        assertEquals(1, layers.of(1, 1, 1));
        assertEquals(1, layers.of(1, 2, 1));
    }
}
