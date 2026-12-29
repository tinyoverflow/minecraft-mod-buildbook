package me.tinyoverflow.buildbook.schematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SchematicReaderTest {
    /** Minecraft 1.20.4. */
    private static final int OLD = 3700;

    @TempDir
    Path folder;

    @BeforeAll
    static void start() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private Schematic read(String name, CompoundTag tag) throws IOException {
        Path file = folder.resolve(name);
        NbtIo.writeCompressed(tag, file);
        return SchematicReader.read(file);
    }

    @Test
    void blocksThatAModHasReplacedAreThoseOfMinecraft() {
        assertEquals(Blocks.CRAFTING_TABLE.defaultBlockState(), SchematicReader.state(block("visualworkbench:minecraft/crafting_table"), OLD));
        assertEquals(Blocks.CRAFTING_TABLE.defaultBlockState(), SchematicReader.state(block("visualworkbench:minecraft/crafting_table"), Integer.MAX_VALUE));
        assertTrue(SchematicReader.state(block("somemod:minecraft/nothing"), OLD).isAir());
    }

    /** Some websites unpack the files. */
    @Test
    void readsFilesThatAreNotCompressed() throws IOException {
        Path file = folder.resolve("unpacked.litematic");
        NbtIo.write(litematic(10, 0), file);
        assertEquals(SchematicInfo.of(read("packed.litematic", litematic(10, 0))), SchematicInfo.of(SchematicReader.read(file)));
        Files.writeString(file, "");
        assertThrows(IOException.class, () -> SchematicReader.read(file));
    }

    private static CompoundTag block(String name, String... properties) {
        var tag = new CompoundTag();
        tag.putString("Name", name);
        var all = new CompoundTag();
        for (int i = 0; i < properties.length; i += 2) all.putString(properties[i], properties[i + 1]);
        if (!all.isEmpty()) tag.put("Properties", all);
        return tag;
    }

    private static ListTag list(CompoundTag... tags) {
        var list = new ListTag();
        list.addAll(List.of(tags));
        return list;
    }

    private static ListTag numbers(int... numbers) {
        var list = new ListTag();
        for (int it : numbers) list.add(IntTag.valueOf(it));
        return list;
    }

    private static CompoundTag vector(int x, int y, int z) {
        var tag = new CompoundTag();
        tag.putInt("x", x);
        tag.putInt("y", y);
        tag.putInt("z", z);
        return tag;
    }

    /** Six kinds need three bits, so the 22nd block is in two longs. */
    private static CompoundTag litematic(int sizeX, int x) {
        var region = new CompoundTag();
        region.put("Position", vector(x, 0, 0));
        region.put("Size", vector(sizeX, 1, 3));
        region.put("BlockStatePalette", list(block("minecraft:air"), block("minecraft:stone"), block("minecraft:dirt"), block("minecraft:glass"), block("minecraft:grass"), block("minecraft:oak_stairs", "facing", "east", "half", "top")));
        long[] data = new long[2];
        int[] ids = new int[30];
        ids[1] = 1;
        ids[21] = 5;
        ids[29] = 2;
        for (int i = 0; i < 30; i++) for (int bit = 0; bit < 3; bit++) if ((ids[i] >> bit & 1) != 0) data[(i * 3 + bit) / 64] |= 1L << (i * 3 + bit) % 64;
        region.putLongArray("BlockStates", data);
        var regions = new CompoundTag();
        regions.put("a", region);
        var tag = new CompoundTag();
        tag.putInt("MinecraftDataVersion", OLD);
        tag.put("Regions", regions);
        return tag;
    }

    @Test
    void litematica() throws IOException {
        var schematic = read("a.litematic", litematic(10, 4));
        assertEquals(List.of(10, 1, 3), List.of(schematic.getWidth(), schematic.getHeight(), schematic.getDepth()));
        assertEquals(Blocks.AIR.defaultBlockState(), schematic.get(0, 0, 0));
        assertEquals(Blocks.STONE.defaultBlockState(), schematic.get(1, 0, 0));
        var stairs = schematic.get(1, 0, 2);
        assertTrue(stairs.is(Blocks.OAK_STAIRS));
        assertEquals(Direction.EAST, stairs.getValue(StairBlock.FACING));
        assertEquals(Blocks.DIRT.defaultBlockState(), schematic.get(9, 0, 2));
    }

    @Test
    void severalPartsAndSizesBelowZero() throws IOException {
        var tag = litematic(-10, 9);
        var regions = tag.getCompoundOrEmpty("Regions");
        regions.put("b", litematic(10, 20).getCompoundOrEmpty("Regions").getCompoundOrEmpty("a"));
        var schematic = read("a.litematic", tag);
        // The first one is from 0 to 9, and the other one from 20 to 29.
        assertEquals(30, schematic.getWidth());
        assertEquals(Blocks.STONE.defaultBlockState(), schematic.get(1, 0, 0));
        assertEquals(Blocks.STONE.defaultBlockState(), schematic.get(21, 0, 0));
    }

    private static CompoundTag sponge(boolean third) {
        var palette = new CompoundTag();
        palette.putInt("minecraft:air", 0);
        palette.putInt("minecraft:oak_stairs[facing=south,half=bottom]", 1);
        for (int i = 2; i < 200; i++) palette.putInt("minecraft:light[level=" + i % 16 + "," + i + "=a]", i);
        palette.putInt("minecraft:stone", 200);
        // 200 needs two bytes.
        byte[] data = {0, 1, (byte) 200, 1, 0};
        var tag = new CompoundTag();
        tag.putInt("DataVersion", OLD);
        tag.putShort("Width", (short) 2);
        tag.putShort("Height", (short) 1);
        tag.putShort("Length", (short) 2);
        if (!third) {
            tag.put("Palette", palette);
            tag.putByteArray("BlockData", data);
            return tag;
        }
        var blocks = new CompoundTag();
        blocks.put("Palette", palette);
        blocks.putByteArray("Data", data);
        tag.put("Blocks", blocks);
        var root = new CompoundTag();
        root.put("Schematic", tag);
        return root;
    }

    @Test
    void worldEdit() throws IOException {
        for (boolean third : new boolean[] {false, true}) {
            var schematic = read("a.schem", sponge(third));
            assertEquals(Direction.SOUTH, schematic.get(1, 0, 0).getValue(StairBlock.FACING));
            assertEquals(Blocks.STONE.defaultBlockState(), schematic.get(0, 0, 1));
        }
    }

    private static CompoundTag structure(int version, CompoundTag... palette) {
        var block = new CompoundTag();
        block.put("pos", numbers(1, 2, 3));
        block.putInt("state", 0);
        var tag = new CompoundTag();
        tag.putInt("DataVersion", version);
        tag.put("size", numbers(2, 3, 4));
        tag.put("palette", list(palette));
        tag.put("blocks", list(block));
        return tag;
    }

    @Test
    void structureBlocks() throws IOException {
        // It has another name since 1.20.3.
        assertEquals(Blocks.SHORT_GRASS.defaultBlockState(), read("a.nbt", structure(3600, block("minecraft:grass"))).get(1, 2, 3));
        int now = SharedConstants.getCurrentVersion().dataVersion().version();
        assertEquals(Blocks.STONE.defaultBlockState(), read("a.nbt", structure(now, block("minecraft:stone"))).get(1, 2, 3));
    }

    @Test
    void brokenFiles() throws IOException {
        var huge = structure(OLD, block("minecraft:stone"));
        huge.put("size", numbers(100_000, 100_000, 100_000));
        assertThrows(IOException.class, () -> read("a.nbt", huge));
        var outside = structure(OLD, block("minecraft:stone"));
        outside.put("size", numbers(1, 1, 1));
        assertThrows(IOException.class, () -> read("a.nbt", outside));
        assertThrows(IOException.class, () -> read("a.schem", new CompoundTag()));
        assertThrows(IOException.class, () -> read("a.litematic", new CompoundTag()));
        Files.writeString(folder.resolve("text.nbt"), "Hello");
        assertThrows(IOException.class, () -> SchematicReader.read(folder.resolve("text.nbt")));
    }

    @Test
    void files() throws IOException {
        Files.createDirectories(folder.resolve("Houses"));
        for (String it : List.of("Houses/mill.LITEMATIC", "bridge.schem", "readme.txt")) Files.writeString(folder.resolve(it), "");
        assertEquals(List.of("bridge.schem", "Houses/mill.LITEMATIC"), SchematicFiles.list(folder));
        assertEquals("mill", SchematicFiles.nameOf("Houses/mill.LITEMATIC"));
        assertThrows(IOException.class, () -> SchematicFiles.find(folder, "../secret.nbt"));
    }
}
