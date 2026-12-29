package me.tinyoverflow.buildbook.count;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MistakeTest {
    @BeforeAll
    static void start() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void saysWhatIsDifferent() {
        var stairs = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
        assertEquals(way("east", "north"), Mistake.of(stairs.setValue(StairBlock.FACING, Direction.EAST), stairs).getWay());
        assertEquals(way("top", "bottom"), Mistake.of(stairs.setValue(StairBlock.HALF, Half.TOP), stairs).getWay());
        assertNull(Mistake.of(stairs, stairs));
        assertNull(Mistake.of(Blocks.AIR.defaultBlockState(), stairs));
        var other = Mistake.of(Blocks.STONE.defaultBlockState(), stairs);
        assertFalse(other.turned());
        assertNull(other.getWay());
    }

    @Test
    void aDoorIsOnlyOneMistake() {
        var door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
        var turned = door.setValue(DoorBlock.FACING, Direction.EAST);
        assertNotNull(Mistake.of(turned, door));
        assertNull(Mistake.of(turned.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER)));
    }

    @Test
    void everythingSaysHowItShouldBe() {
        // All that can be placed in more than one way.
        for (var block : BuiltInRegistries.BLOCK) {
            for (var wanted : block.getStateDefinition().getPossibleStates()) {
                var mistake = Mistake.of(block.defaultBlockState(), wanted);
                if (mistake != null) assertNotNull(mistake.getWay(), wanted.toString());
            }
        }
        var sign = Blocks.OAK_SIGN.defaultBlockState();
        assertEquals(way("north", "west_southwest"), Mistake.of(sign, sign.setValue(StandingSignBlock.ROTATION, 3)).getWay());
        var skull = Blocks.SKELETON_SKULL.defaultBlockState();
        assertEquals(way("north", "south"), Mistake.of(skull, skull.setValue(SkullBlock.ROTATION, 8)).getWay());
        assertEquals(way("wall", "floor"), Mistake.of(Blocks.WALL_TORCH.defaultBlockState(), Blocks.TORCH.defaultBlockState()).getWay());
        assertEquals(way("wall", "ceiling"), Mistake.of(Blocks.OAK_WALL_HANGING_SIGN.defaultBlockState(), Blocks.OAK_HANGING_SIGN.defaultBlockState()).getWay());
    }

    @Test
    void liquidsCanBeSwapped() {
        var water = Blocks.WATER.defaultBlockState();
        var lava = Blocks.LAVA.defaultBlockState();
        assertFalse(Mistake.of(lava, water).turned());
        assertNotNull(Mistake.of(water, lava));
        assertNotNull(Mistake.of(lava, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.WATERLOGGED, true)));
        assertNull(Mistake.of(water, water.setValue(LiquidBlock.LEVEL, 3)));
        assertNull(Mistake.of(water, Blocks.STONE.defaultBlockState()));
        assertEquals(Items.LAVA_BUCKET, BlockItems.icon(lava.setValue(LiquidBlock.LEVEL, 3)));
        assertEquals(Items.POPPY, BlockItems.icon(Blocks.POTTED_POPPY.defaultBlockState()));
    }

    private static Mistake.Way way(String placed, String wanted) { return new Mistake.Way(List.of(placed), List.of(wanted)); }
}
