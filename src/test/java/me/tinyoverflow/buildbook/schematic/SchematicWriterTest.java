package me.tinyoverflow.buildbook.schematic;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SchematicWriterTest {
    @TempDir
    Path folder;

    @BeforeAll
    static void start() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private void comesBack(Schematic schematic) throws IOException {
        for (var format : SchematicFormat.values()) comesBack(schematic, format);
    }

    private void comesBack(Schematic schematic, SchematicFormat format) throws IOException {
        var read = SchematicReader.read(folder.resolve(SchematicWriter.write(folder, "a", schematic, format)));
        assertEquals(List.of(schematic.getWidth(), schematic.getHeight(), schematic.getDepth()), List.of(read.getWidth(), read.getHeight(), read.getDepth()));
        for (int x = 0; x < schematic.getWidth(); x++) for (int y = 0; y < schematic.getHeight(); y++) for (int z = 0; z < schematic.getDepth(); z++)
            assertEquals(schematic.get(x, y, z), read.get(x, y, z), x + " " + y + " " + z);
    }

    @Test
    void everythingComesBack() throws IOException {
        var small = new Schematic(3, 2, 1);
        small.set(0, 0, 0, Blocks.STONE.defaultBlockState());
        small.set(2, 1, 0, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
        comesBack(small);
        // With so many kinds, their numbers do not end where a long ends.
        var large = new Schematic(19, 23, 17);
        var kinds = BuiltInRegistries.BLOCK.stream().filter(it -> it != Blocks.STRUCTURE_VOID).limit(300).toList();
        int next = 0;
        for (int x = 0; x < 19; x++) for (int y = 0; y < 23; y++) for (int z = 0; z < 17; z++) large.set(x, y, z, kinds.get(next++ % kinds.size()).defaultBlockState());
        comesBack(large);
    }

    @Test
    void nobodyNeedsWhatNobodyCanSee() throws IOException {
        var schematic = new Schematic(4, 1, 1);
        schematic.set(0, 0, 0, Blocks.LIGHT.defaultBlockState());
        schematic.set(1, 0, 0, Blocks.BARRIER.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
        schematic.set(2, 0, 0, Blocks.STONE.defaultBlockState());
        Path file = folder.resolve(SchematicWriter.write(folder, "Mill", schematic, SchematicFormat.LITEMATIC));
        var read = SchematicReader.read(file, false);
        assertEquals(List.of(Blocks.AIR, Blocks.WATER, Blocks.STONE), List.of(read.get(0, 0, 0).getBlock(), read.get(1, 0, 0).getBlock(), read.get(2, 0, 0).getBlock()));
        assertEquals(2, SchematicInfo.of(read).blocks());
        assertEquals(Blocks.LIGHT, SchematicReader.read(file, true).get(0, 0, 0).getBlock());
    }

    @Test
    void neverReplacesAFile() throws IOException {
        var schematic = new Schematic(1, 1, 1);
        assertEquals("Haus.schem", SchematicWriter.write(folder, "Haus", schematic, SchematicFormat.SCHEM));
        assertEquals("Haus (2).schem", SchematicWriter.write(folder, "Haus", schematic, SchematicFormat.SCHEM));
        assertEquals("Haus (3).schem", SchematicWriter.write(folder, "Haus", schematic, SchematicFormat.SCHEM));
        assertEquals("Haus.litematic", SchematicWriter.write(folder, "Haus", schematic, SchematicFormat.LITEMATIC));
        try (var files = Files.list(folder)) {
            assertEquals(4, files.count());
        }
    }

    @Test
    void namesFitEverySystem() {
        assertEquals("Haus am See", SchematicWriter.fileName(" Haus am See. "));
        assertEquals("_.._Turm_ 1_2", SchematicWriter.fileName("/../Turm: 1/2"));
        assertEquals("versteckt", SchematicWriter.fileName(".versteckt"));
        assertEquals("_", SchematicWriter.fileName("..."));
        assertEquals("_CON", SchematicWriter.fileName("CON"));
        assertEquals("Console", SchematicWriter.fileName("Console"));
    }
}
