package me.tinyoverflow.buildbook.count;

import static org.junit.jupiter.api.Assertions.*;

import me.tinyoverflow.buildbook.core.Contents;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.core.Tally;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AgingTest {
    @BeforeAll
    static void start() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static boolean same(String before, String now) {
        return Aging.isSame(Contents.parse("minecraft:" + before), Contents.parse("minecraft:" + now));
    }

    private static BlockState state(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.parse("minecraft:" + id)).defaultBlockState();
    }

    @Test
    void copperAndGroundChangeByThemselves() {
        assertTrue(same("cut_copper*1", "waxed_oxidized_cut_copper*1"));
        assertTrue(same("copper_block*1", "exposed_copper*1"));
        assertTrue(same("grass_block*1", "dirt*1"));
        assertFalse(same("cut_copper*1", "copper_block*1"));
        assertFalse(same("cut_copper_slab*1", "waxed_cut_copper_slab*2"));
        assertFalse(same("stone*1", "dirt*1"));
        assertFalse(Aging.isSame(Contents.NOTHING, Contents.NOTHING));
    }

    @Test
    void oldCopperCountsForWhatIsNeeded() {
        var project = Project.create("");
        project.add("minecraft:cut_copper", 64);
        var tally = new Tally().add("minecraft:cut_copper", 3, 0).add("minecraft:waxed_cut_copper", 4, 0).add("minecraft:exposed_cut_copper", 5, 0).add("minecraft:stone", 6, 0);
        assertEquals(12, Aging.built(project, "minecraft:cut_copper", tally));
        project.add("minecraft:waxed_cut_copper", 8);
        assertEquals(8, Aging.built(project, "minecraft:cut_copper", tally));
        assertEquals(4, Aging.built(project, "minecraft:waxed_cut_copper", tally));
    }

    @Test
    void oldCopperIsRightInASchematic() {
        var stairs = state("cut_copper_stairs").setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        var old = state("waxed_weathered_cut_copper_stairs");
        var match = BlockItems.compare(old.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST), stairs);
        assertEquals(1, match.contents().count("minecraft:cut_copper_stairs"));
        assertFalse(match.wrong());
        assertTrue(BlockItems.compare(old.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST), stairs).wrong());
    }
}
