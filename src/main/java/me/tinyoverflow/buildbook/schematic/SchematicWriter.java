package me.tinyoverflow.buildbook.schematic;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.SharedConstants;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.state.BlockState;

/** Writes files that others can read too. */
public final class SchematicWriter {
    /** Of the format of Litematica. */
    private static final int VERSION = 7;
    private static final int SUB_VERSION = 1;
    /** Of the other one, which was made for Sponge. */
    private static final int SPONGE_VERSION = 3;
    /** Its sizes are shorts without a sign. */
    private static final int SPONGE_LARGEST = 0xffff;
    /** Not every system can have those in the name of a file. */
    private static final Pattern FORBIDDEN = Pattern.compile("[\\\\/:*?\"<>|\\p{Cntrl}]");
    private static final Pattern RESERVED = Pattern.compile("(con|prn|aux|nul|com\\d|lpt\\d)(\\..*)?");

    private SchematicWriter() {}

    /** What the player typed as the name of a file, without its ending. */
    static String fileName(String name) {
        String clean = FORBIDDEN.matcher(name).replaceAll("_").strip().replaceAll("^\\.+|[. ]+$", "");
        return clean.isEmpty() || RESERVED.matcher(clean.toLowerCase(Locale.ROOT)).matches() ? "_" + clean : clean;
    }

    /**
     * Never replaces a file, the new one gets a number instead.
     *
     * @return the name of the file
     */
    static String write(Path folder, String name, Schematic schematic, SchematicFormat format) throws IOException {
        Files.createDirectories(folder);
        // Nobody should find half of a file, for example when the disk is full.
        Path part = Files.createTempFile(folder, "buildbook", ".tmp");
        try {
            NbtIo.writeCompressed(format == SchematicFormat.SCHEM ? toSponge(name, schematic) : toLitematica(name, schematic), part);
            String wanted = fileName(name);
            for (int i = 1; ; i++) {
                Path file = folder.resolve((i == 1 ? wanted : wanted + " (" + i + ")") + format.ending);
                if (Files.exists(file)) continue;
                try {
                    Files.move(part, file);
                    return file.getFileName().toString();
                } catch (FileAlreadyExistsException e) {
                    // Somebody else was faster.
                }
            }
        } finally {
            Files.deleteIfExists(part);
        }
    }

    private static CompoundTag vector(int x, int y, int z) {
        var tag = new CompoundTag();
        tag.putInt("x", x);
        tag.putInt("y", y);
        tag.putInt("z", z);
        return tag;
    }

    private static CompoundTag sign(Fitting sign, Schematic schematic) {
        var pos = sign.pos();
        var tag = sign.data().copy();
        tag.merge(vector(pos.getX(), pos.getY(), pos.getZ()));
        boolean hanging = BuiltInRegistries.BLOCK.getKey(schematic.get(pos.getX(), pos.getY(), pos.getZ()).getBlock()).getPath().endsWith("hanging_sign");
        tag.putString("id", hanging ? "minecraft:hanging_sign" : "minecraft:sign");
        return tag;
    }

    /** As in <a href="https://github.com/SpongePowered/Schematic-Specification">its description</a>. */
    private static CompoundTag toSponge(String name, Schematic schematic) throws IOException {
        int width = schematic.getWidth();
        int height = schematic.getHeight();
        int depth = schematic.getDepth();
        if (Math.max(width, Math.max(height, depth)) > SPONGE_LARGEST) throw new IOException("Too large for this format");
        var ids = new HashMap<BlockState, Integer>();
        var palette = new CompoundTag();
        for (var it : schematic.getPalette()) {
            palette.putInt(BlockStateParser.serialize(it), ids.size());
            ids.put(it, ids.size());
        }
        var data = new ByteArrayOutputStream(width * height * depth);
        for (int y = 0; y < height; y++) for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
            int id = ids.get(schematic.get(x, y, z));
            // Seven bits at a time, and the eighth one says that there are more.
            for (; id > 127; id >>>= 7) data.write(id & 127 | 128);
            data.write(id);
        }

        var signs = new ListTag();
        var entities = new ListTag();
        for (Fitting it : schematic.getFittings()) {
            boolean isSign = it.kind() == Fitting.Kind.SIGN;
            var about = isSign ? sign(it, schematic) : it.toEntity();
            var entry = new CompoundTag();
            if (isSign) entry.putIntArray("Pos", new int[] {it.pos().getX(), it.pos().getY(), it.pos().getZ()});
            else entry.put("Pos", about.get("Pos").copy());
            entry.putString("Id", about.getStringOr("id", ""));
            // Litematica needs the id here too.
            entry.put("Data", about);
            (isSign ? signs : entities).add(entry);
        }
        var blocks = new CompoundTag();
        blocks.put("Palette", palette);
        blocks.putByteArray("Data", data.toByteArray());
        blocks.put("BlockEntities", signs);

        var about = new CompoundTag();
        about.putString("Name", name);
        // Without the author, as below.
        about.putLong("Date", System.currentTimeMillis());

        var tag = new CompoundTag();
        tag.putInt("Version", SPONGE_VERSION);
        tag.putInt("DataVersion", SharedConstants.getCurrentVersion().dataVersion().version());
        tag.put("Metadata", about);
        tag.putShort("Width", (short) width);
        tag.putShort("Height", (short) height);
        tag.putShort("Length", (short) depth);
        tag.putIntArray("Offset", new int[3]);
        tag.put("Blocks", blocks);
        tag.put("Entities", entities);
        var root = new CompoundTag();
        root.put("Schematic", tag);
        return root;
    }

    private static CompoundTag toLitematica(String name, Schematic schematic) {
        int width = schematic.getWidth();
        int height = schematic.getHeight();
        int depth = schematic.getDepth();
        var ids = new HashMap<BlockState, Integer>();
        var palette = new ListTag();
        for (var it : schematic.getPalette()) {
            ids.put(it, palette.size());
            palette.add(NbtUtils.writeBlockState(it));
        }
        // The numbers follow each other without a gap, also from one long to the next.
        int bits = Math.max(2, Integer.SIZE - Integer.numberOfLeadingZeros(palette.size() - 1));
        long volume = (long) width * height * depth;
        long[] blocks = new long[Math.toIntExact((volume * bits + 63) / 64)];
        int count = 0;
        long bit = 0;
        for (int y = 0; y < height; y++) for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++, bit += bits) {
            var state = schematic.get(x, y, z);
            if (state.isAir()) continue;
            count++;
            long id = ids.get(state);
            int at = (int) (bit >> 6);
            int shift = (int) (bit & 63);
            blocks[at] |= id << shift;
            if (shift + bits > 64) blocks[at + 1] |= id >>> 64 - shift;
        }

        var region = new CompoundTag();
        region.put("Position", vector(0, 0, 0));
        region.put("Size", vector(width, height, depth));
        region.put("BlockStatePalette", palette);
        region.putLongArray("BlockStates", blocks);
        // The game does not tell what is inside of a chest.
        var signs = new ListTag();
        var entities = new ListTag();
        for (Fitting it : schematic.getFittings()) {
            if (it.kind() == Fitting.Kind.SIGN) signs.add(sign(it, schematic));
            else entities.add(it.toEntity());
        }
        region.put("TileEntities", signs);
        region.put("Entities", entities);
        region.put("PendingBlockTicks", new ListTag());
        region.put("PendingFluidTicks", new ListTag());
        var regions = new CompoundTag();
        regions.put(name, region);

        var about = new CompoundTag();
        about.putString("Name", name);
        // Those files are shared, and not everybody wants to have their name in them.
        about.putString("Author", "");
        about.putString("Description", "");
        about.putInt("RegionCount", 1);
        about.putInt("TotalVolume", (int) volume);
        about.putInt("TotalBlocks", count);
        long now = System.currentTimeMillis();
        about.putLong("TimeCreated", now);
        about.putLong("TimeModified", now);
        about.put("EnclosingSize", vector(width, height, depth));

        var tag = new CompoundTag();
        tag.putInt("MinecraftDataVersion", SharedConstants.getCurrentVersion().dataVersion().version());
        tag.putInt("Version", VERSION);
        tag.putInt("SubVersion", SUB_VERSION);
        tag.put("Metadata", about);
        tag.put("Regions", regions);
        return tag;
    }
}
