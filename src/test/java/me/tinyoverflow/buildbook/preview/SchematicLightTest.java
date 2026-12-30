package me.tinyoverflow.buildbook.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import java.util.Map;
import me.tinyoverflow.buildbook.schematic.Buildings;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SchematicLightTest {
    @BeforeAll
    static void start() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** Walls, a floor and a roof, with air inside. */
    private static Map<BlockPos, BlockState> room(int width, int height, int depth) {
        var blocks = new HashMap<BlockPos, BlockState>();
        for (int y = 0; y < height; y++) for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
            if (x == 0 || y == 0 || z == 0 || x == width - 1 || y == height - 1 || z == depth - 1) blocks.put(new BlockPos(x, y, z), Blocks.STONE.defaultBlockState());
        }
        return blocks;
    }

    private static int sky(SchematicLight light, int x, int y, int z) { return light.get(LightLayer.SKY, new BlockPos(x, y, z)); }
    private static int block(SchematicLight light, int x, int y, int z) { return light.get(LightLayer.BLOCK, new BlockPos(x, y, z)); }

    @Test
    void aClosedRoomIsDark() {
        var light = SchematicLight.of(Buildings.of(20, 5, 5, room(20, 5, 5)));
        assertEquals(0, sky(light, 10, 2, 2));
        assertEquals(15, sky(light, 10, 5, 2));
        assertEquals(15, sky(light, -1, 0, 2));
        assertEquals(15, sky(light, 100, 0, 0));
    }

    @Test
    void lightComesInThroughADoorAndGetsDarker() {
        var blocks = room(20, 5, 5);
        blocks.remove(new BlockPos(0, 1, 2));
        var light = SchematicLight.of(Buildings.of(20, 5, 5, blocks));
        assertEquals(14, sky(light, 0, 1, 2));
        assertEquals(13, sky(light, 1, 1, 2));
        assertEquals(4, sky(light, 10, 1, 2));
    }

    /** Glass takes nothing away from above, and leaves do. */
    @Test
    void theSkyShinesThroughGlass() {
        var blocks = room(5, 6, 5);
        blocks.put(new BlockPos(2, 5, 2), Blocks.GLASS.defaultBlockState());
        assertEquals(15, sky(SchematicLight.of(Buildings.of(5, 6, 5, blocks)), 2, 1, 2));
        blocks.put(new BlockPos(2, 5, 2), Blocks.OAK_LEAVES.defaultBlockState());
        assertEquals(10, sky(SchematicLight.of(Buildings.of(5, 6, 5, blocks)), 2, 1, 2));
    }

    @Test
    void aLanternLightsUpTheRoom() {
        var blocks = room(20, 5, 5);
        blocks.put(new BlockPos(1, 1, 1), Blocks.LANTERN.defaultBlockState());
        blocks.put(new BlockPos(18, 1, 1), Blocks.TORCH.defaultBlockState());
        var light = SchematicLight.of(Buildings.of(20, 5, 5, blocks));
        assertEquals(15, block(light, 1, 1, 1));
        assertEquals(10, block(light, 6, 1, 1));
        assertEquals(14, block(light, 18, 1, 1));
        assertEquals(13, block(light, 17, 1, 1));
        assertEquals(0, block(light, 1, 1, -1));
        assertEquals(0, sky(light, 1, 1, 1));
    }

    /** Slabs let light through, but not where they are closed. */
    @Test
    void aRoofOfSlabsIsClosed() {
        var blocks = room(5, 5, 5);
        for (int z = 0; z < 5; z++) for (int x = 0; x < 5; x++) blocks.put(new BlockPos(x, 4, z), Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
        assertEquals(0, sky(SchematicLight.of(Buildings.of(5, 5, 5, blocks)), 2, 3, 2));
    }

    @Test
    void nothingShinesInFromBelow() {
        var blocks = room(5, 5, 5);
        blocks.keySet().removeIf(it -> it.getY() == 0 && it.getX() > 0 && it.getX() < 4 && it.getZ() > 0 && it.getZ() < 4);
        var light = SchematicLight.of(Buildings.of(5, 5, 5, blocks));
        assertEquals(0, sky(light, 2, 0, 2));
        assertEquals(12, sky(light, 2, -1, 2));
    }

    @Test
    void whatIsTooLargeHasNone() { assertNull(SchematicLight.of(Buildings.of(2000, 300, 2000, Map.of()))); }
}
