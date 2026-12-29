package me.tinyoverflow.buildbook.schematic;

import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFixer;
import com.mojang.serialization.Dynamic;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import me.tinyoverflow.buildbook.Buildbook;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Reads the files of Litematica, of WorldEdit and of the structure blocks of Minecraft. Blocks of older versions are translated.
 * The files come from strangers, so nothing in them is trusted.
 */
public final class SchematicReader {
    /** Endings of the files that can be read. */
    public static final List<String> ENDINGS = List.of(".litematic", ".schem", ".nbt");
    private static final long MEMORY = 512L << 20;
    /** Blocks with the air between them. */
    private static final long LARGEST = 1L << 27;
    /** From before Minecraft wrote it down. */
    private static final int UNKNOWN_VERSION = 1343;

    private SchematicReader() {}

    /** @throws IOException also if there is something wrong with the content */
    public static Schematic read(Path file) throws IOException {
        try {
            var tag = load(file);
            String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
            if (name.endsWith(".litematic")) return readLitematic(tag);
            return name.endsWith(".schem") ? readSponge(tag) : readStructure(tag);
        } catch (RuntimeException e) {
            throw new IOException(file.getFileName() + " cannot be read: " + e.getMessage(), e);
        }
    }

    /** @param invisible whether blocks that nobody can see belong to it */
    public static Schematic read(Path file, boolean invisible) throws IOException {
        var schematic = read(file);
        if (!invisible) schematic.hideInvisible();
        return schematic;
    }

    /** They should be compressed, but some websites unpack them. */
    private static CompoundTag load(Path file) throws IOException {
        try (var in = new BufferedInputStream(Files.newInputStream(file))) {
            in.mark(2);
            boolean compressed = in.read() == 0x1f && in.read() == 0x8b;
            in.reset();
            return compressed ? NbtIo.readCompressed(in, NbtAccounter.create(MEMORY)) : NbtIo.read(new DataInputStream(in), NbtAccounter.create(MEMORY));
        }
    }

    private static Schematic create(long width, long height, long depth) {
        if (Math.max(width, Math.max(height, depth)) > 1 << 20 || width * height > LARGEST || width * height * depth > LARGEST) throw new IllegalArgumentException("Too large");
        return new Schematic((int) width, (int) height, (int) depth);
    }

    private static int number(CompoundTag tag, String key) { return tag.getInt(key).orElseThrow(() -> new IllegalArgumentException(key + " is missing")); }
    private static CompoundTag compound(CompoundTag tag, String key) { return tag.getCompound(key).orElseThrow(() -> new IllegalArgumentException(key + " is missing")); }

    /** Translates something from an older version. */
    private static CompoundTag update(DSL.TypeReference type, CompoundTag tag, int version) {
        DataFixer fixer = DataFixers.getDataFixer();
        int now = SharedConstants.getCurrentVersion().dataVersion().version();
        return version >= now ? tag : (CompoundTag) fixer.update(type, new Dynamic<>(NbtOps.INSTANCE, tag), version, now).getValue();
    }

    /** What hangs, stands or is written somewhere. A building without that is better than none, so what is broken is left out. */
    private static void addAll(Schematic schematic, ListTag list, Function<CompoundTag, Fitting> reader) {
        int broken = 0;
        for (var it : list) {
            try {
                var fitting = reader.apply(it.asCompound().orElseThrow());
                if (fitting != null) schematic.add(fitting);
            } catch (RuntimeException e) {
                broken++;
            }
        }
        if (broken > 0) Buildbook.LOGGER.warn("{} signs or entities of a schematic cannot be read", broken);
    }

    private static Fitting sign(CompoundTag tag, String id, BlockPos pos, int version) {
        if (!id.endsWith("sign")) return null;
        var named = tag.copy();
        named.putString("id", id);
        return Fitting.ofSign(update(References.BLOCK_ENTITY, named, version), pos);
    }

    private static Fitting entity(CompoundTag tag, String id, Vec3 at, int version) {
        var named = tag.copy();
        named.putString("id", id);
        var fixed = update(References.ENTITY, named, version);
        return Fitting.ofEntity(fixed.getStringOr("id", ""), fixed, at);
    }

    private static Vec3 vector(ListTag list) { return new Vec3(list.getDouble(0).orElseThrow(), list.getDouble(1).orElseThrow(), list.getDouble(2).orElseThrow()); }

    /** What {@link NbtUtils} expects, from any version. */
    static BlockState state(CompoundTag tag, int version) {
        var fixed = update(References.BLOCK_STATE, tag, version);
        // Some mods still write the old names of these two.
        if (!fixed.contains("id") && fixed.contains("Name")) {
            fixed = fixed.copy();
            fixed.put("id", fixed.get("Name"));
            if (fixed.contains("Properties")) fixed.put("properties", fixed.get("Properties"));
        }
        // Some mods replace blocks of Minecraft with their own, for example visualworkbench:minecraft/crafting_table.
        var id = Identifier.tryParse(fixed.getStringOr("id", ""));
        if (id != null && id.getPath().startsWith("minecraft/") && !BuiltInRegistries.BLOCK.containsKey(id)) {
            fixed = fixed.copy();
            fixed.putString("id", "minecraft:" + id.getPath().substring("minecraft/".length()));
        }
        var state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK, fixed);
        // Those would be in the way when it is built.
        return state.is(Blocks.STRUCTURE_VOID) ? Blocks.AIR.defaultBlockState() : state;
    }

    private static List<BlockState> states(ListTag palette, int version) {
        var states = new ArrayList<BlockState>();
        for (var it : palette) states.add(state(it.asCompound().orElseThrow(), version));
        return states;
    }

    /** One part of a file of Litematica. A size below 0 goes to the other side. */
    private record Region(int x, int y, int z, int width, int height, int depth, List<BlockState> states, long[] blocks) {
        private static Region of(CompoundTag tag, int version) {
            var at = compound(tag, "Position");
            var size = compound(tag, "Size");
            int width = number(size, "x");
            int height = number(size, "y");
            int depth = number(size, "z");
            return new Region(start(number(at, "x"), width), start(number(at, "y"), height), start(number(at, "z"), depth), Math.abs(width), Math.abs(height), Math.abs(depth),
                SchematicReader.states(tag.getListOrEmpty("BlockStatePalette"), version), tag.getLongArray("BlockStates").orElseThrow());
        }

        private static int start(int at, int size) { return size < 0 ? at + size + 1 : at; }
    }

    private static Schematic readLitematic(CompoundTag tag) {
        int version = tag.getIntOr("MinecraftDataVersion", UNKNOWN_VERSION);
        var parts = compound(tag, "Regions");
        var regions = new ArrayList<Region>();
        for (String name : parts.keySet()) regions.add(Region.of(compound(parts, name), version));
        if (regions.isEmpty()) throw new IllegalArgumentException("It is empty");
        long left = regions.stream().mapToLong(Region::x).min().getAsLong();
        long bottom = regions.stream().mapToLong(Region::y).min().getAsLong();
        long front = regions.stream().mapToLong(Region::z).min().getAsLong();
        var schematic = create(regions.stream().mapToLong(it -> (long) it.x + it.width).max().getAsLong() - left,
            regions.stream().mapToLong(it -> (long) it.y + it.height).max().getAsLong() - bottom, regions.stream().mapToLong(it -> (long) it.z + it.depth).max().getAsLong() - front);
        for (Region it : regions) {
            // The numbers follow each other without a gap, also from one long to the next.
            int bits = Math.max(2, Integer.SIZE - Integer.numberOfLeadingZeros(it.states.size() - 1));
            long mask = (1L << bits) - 1;
            long count = (long) it.width * it.height * it.depth;
            if ((count * bits + 63) / 64 > it.blocks.length) throw new IllegalArgumentException("There are blocks missing");
            long bit = 0;
            for (int y = 0; y < it.height; y++) for (int z = 0; z < it.depth; z++) for (int x = 0; x < it.width; x++, bit += bits) {
                int at = (int) (bit >> 6);
                int shift = (int) (bit & 63);
                long id = it.blocks[at] >>> shift;
                if (shift + bits > 64) id |= it.blocks[at + 1] << 64 - shift;
                var state = it.states.get((int) (id & mask));
                if (!state.isAir()) schematic.set((int) (it.x - left) + x, (int) (it.y - bottom) + y, (int) (it.z - front) + z, state);
            }
        }
        for (String name : parts.keySet()) {
            var part = compound(parts, name);
            var at = compound(part, "Position");
            var size = compound(part, "Size");
            // Signs are counted from the lowest corner, but everything else from the one that was chosen first.
            var first = new Vec3(number(at, "x") - left, number(at, "y") - bottom, number(at, "z") - front);
            var lowest = new BlockPos((int) (Region.start(number(at, "x"), number(size, "x")) - left), (int) (Region.start(number(at, "y"), number(size, "y")) - bottom), (int) (Region.start(number(at, "z"), number(size, "z")) - front));
            addAll(schematic, part.getListOrEmpty("TileEntities"), it -> sign(it, it.getStringOr("id", ""), lowest.offset(number(it, "x"), number(it, "y"), number(it, "z")), version));
            addAll(schematic, part.getListOrEmpty("Entities"), it -> entity(it, it.getStringOr("id", ""), vector(it.getListOrEmpty("Pos")).add(first), version));
        }
        return schematic;
    }

    /** The format of WorldEdit, in its versions 1 to 3. */
    private static Schematic readSponge(CompoundTag root) {
        var tag = root.getCompound("Schematic").orElse(root);
        int version = tag.getIntOr("DataVersion", UNKNOWN_VERSION);
        // They are shorts without a sign.
        int width = number(tag, "Width") & 0xffff;
        int height = number(tag, "Height") & 0xffff;
        int depth = number(tag, "Length") & 0xffff;
        var schematic = create(width, height, depth);
        var blocks = tag.getCompound("Blocks").orElse(null);
        var names = blocks == null ? compound(tag, "Palette") : compound(blocks, "Palette");
        byte[] data = (blocks == null ? tag.getByteArray("BlockData") : blocks.getByteArray("Data")).orElseThrow(() -> new IllegalArgumentException("There are no blocks"));
        var states = new BlockState[names.size()];
        for (String name : names.keySet()) states[number(names, name)] = state(parse(name), version);
        int at = 0;
        for (int y = 0; y < height; y++) for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
            int id = 0;
            int shift = 0;
            byte next;
            do {
                next = data[at++];
                id |= (next & 127) << shift;
                shift += 7;
            } while (next < 0);
            if (!states[id].isAir()) schematic.set(x, y, z, states[id]);
        }
        var signs = blocks != null ? blocks.getListOrEmpty("BlockEntities") : tag.getListOrEmpty(tag.contains("BlockEntities") ? "BlockEntities" : "TileEntities");
        addAll(schematic, signs, it -> {
            int[] pos = it.getIntArray("Pos").orElseThrow();
            return sign(it.getCompound("Data").orElse(it), it.getStringOr("Id", ""), new BlockPos(pos[0], pos[1], pos[2]), version);
        });
        // In its version 2 their places are those in the world where it was copied.
        int[] offset = blocks == null ? tag.getIntArray("Offset").filter(it -> it.length == 3).orElse(null) : null;
        addAll(schematic, tag.getListOrEmpty("Entities"), it -> {
            var place = vector(it.getListOrEmpty("Pos"));
            var moved = offset == null ? place : place.subtract(offset[0], offset[1], offset[2]);
            boolean inside = moved.x >= 0 && moved.y >= 0 && moved.z >= 0 && moved.x <= width && moved.y <= height && moved.z <= depth;
            return entity(it.getCompound("Data").orElse(it), it.getStringOr("Id", ""), inside ? moved : place, version);
        });
        return schematic;
    }

    /** From {@code minecraft:oak_stairs[facing=east,half=top]}. */
    private static CompoundTag parse(String name) {
        var tag = new CompoundTag();
        int start = name.indexOf('[');
        tag.putString("Name", start < 0 ? name : name.substring(0, start));
        if (start < 0) return tag;
        var properties = new CompoundTag();
        for (String it : name.substring(start + 1, name.lastIndexOf(']')).split(",")) {
            int equals = it.indexOf('=');
            if (equals > 0) properties.putString(it.substring(0, equals), it.substring(equals + 1));
        }
        tag.put("Properties", properties);
        return tag;
    }

    private static Schematic readStructure(CompoundTag tag) {
        int version = tag.getIntOr("DataVersion", UNKNOWN_VERSION);
        var size = tag.getListOrEmpty("size");
        var schematic = create(number(size, 0), number(size, 1), number(size, 2));
        // Some have several looks, for example shipwrecks. The first one is as good as the others.
        var palette = tag.getList("palette").orElseGet(() -> tag.getListOrEmpty("palettes").getListOrEmpty(0));
        var states = states(palette, version);
        for (var it : tag.getListOrEmpty("blocks")) {
            var block = it.asCompound().orElseThrow();
            var at = block.getListOrEmpty("pos");
            schematic.set(number(at, 0), number(at, 1), number(at, 2), states.get(number(block, "state")));
        }
        addAll(schematic, tag.getListOrEmpty("blocks"), it -> {
            var data = it.getCompound("nbt").orElse(null);
            var at = it.getListOrEmpty("pos");
            return data == null ? null : sign(data, data.getStringOr("id", ""), new BlockPos(number(at, 0), number(at, 1), number(at, 2)), version);
        });
        addAll(schematic, tag.getListOrEmpty("entities"), it -> {
            var data = compound(it, "nbt");
            return entity(data, data.getStringOr("id", ""), vector(it.getListOrEmpty("pos")), version);
        });
        return schematic;
    }

    private static int number(ListTag list, int index) { return list.getInt(index).orElseThrow(() -> new IllegalArgumentException("A number is missing")); }
}
