package me.tinyoverflow.buildbook.schematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class FrontTest {
    @BeforeAll
    static void start() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** Walls around 7 x 7 blocks. */
    private static Schematic house() {
        var house = new Schematic(7, 3, 7);
        for (int y = 0; y < 3; y++) for (int i = 0; i < 7; i++) {
            house.set(i, y, 0, Blocks.STONE.defaultBlockState());
            house.set(i, y, 6, Blocks.STONE.defaultBlockState());
            house.set(0, y, i, Blocks.STONE.defaultBlockState());
            house.set(6, y, i, Blocks.STONE.defaultBlockState());
        }
        return house;
    }

    private static void door(Schematic house, int x, int z, Direction facing) {
        var door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, facing);
        house.set(x, 0, z, door);
        house.set(x, 1, z, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }

    @Test
    void isWhereTheDoorLeadsOutside() {
        assertNull(Front.of(house()));
        var house = house();
        door(house, 3, 0, Direction.SOUTH);
        assertEquals(Direction.NORTH, Front.of(house));
        // Placed from the inside.
        house = house();
        door(house, 3, 0, Direction.NORTH);
        assertEquals(Direction.NORTH, Front.of(house));
        house = house();
        door(house, 6, 3, Direction.WEST);
        assertEquals(Direction.EAST, Front.of(house));
    }

    @Test
    void doorsInsideCountLess() {
        var house = house();
        for (int i = 1; i < 6; i++) for (int y = 0; y < 3; y++) house.set(3, y, i, Blocks.STONE.defaultBlockState());
        door(house, 3, 2, Direction.EAST);
        door(house, 3, 4, Direction.EAST);
        door(house, 1, 6, Direction.NORTH);
        assertEquals(Direction.SOUTH, Front.of(house));
    }

    @Test
    void aSignIsEnough() {
        var stall = house();
        stall.set(0, 1, 3, Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, Direction.WEST));
        assertEquals(Direction.WEST, Front.of(stall));
    }
}
