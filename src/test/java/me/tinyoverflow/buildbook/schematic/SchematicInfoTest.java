package me.tinyoverflow.buildbook.schematic;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import me.tinyoverflow.buildbook.schematic.SchematicInfo.Material;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SchematicInfoTest {
    @BeforeAll
    static void start() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void countsBlocksAndItems() {
        var schematic = new Schematic(20, 3, 2);
        for (int x = 0; x < 20; x++) schematic.set(x, 0, 0, Blocks.STONE.defaultBlockState());
        schematic.set(1, 1, 1, Blocks.OAK_DOOR.defaultBlockState());
        schematic.set(1, 2, 1, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        var info = SchematicInfo.of(schematic);
        assertEquals(22, info.blocks());
        assertEquals(List.of(20, 3, 2), List.of(info.width(), info.height(), info.depth()));
        assertEquals(List.of(new Material("minecraft:stone", 20), new Material("minecraft:oak_door", 1)), info.materials());
    }
}
