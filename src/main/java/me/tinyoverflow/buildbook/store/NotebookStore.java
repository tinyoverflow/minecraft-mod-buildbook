package me.tinyoverflow.buildbook.store;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import me.tinyoverflow.buildbook.core.Notebook;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** One file for each server. The version before stays as a backup, and what cannot be read is renamed and never overwritten. */
public final class NotebookStore {
    public enum Problem { BACKUP_USED, UNREADABLE, NEWER_VERSION }

    /** @param problem null if everything is fine */
    public record Loaded(Notebook notebook, Problem problem) {}

    private static final Logger LOGGER = LoggerFactory.getLogger("Buildbook");

    private final Path folder;
    /** Servers whose file has to stay as it is. True if the player already knows that nothing is saved. */
    private final Map<String, Boolean> readOnly = new ConcurrentHashMap<>();

    public NotebookStore(Path folder) {
        this.folder = folder;
    }

    private static Loaded empty(Problem problem) {
        return new Loaded(new Notebook(List.of(), null), problem);
    }

    public Loaded load(String server) {
        Path file = file(server);
        Path backup = beside(file, ".bak");
        if (!Files.exists(file) && !Files.exists(backup)) return empty(null);
        for (Path source : List.of(file, backup)) {
            if (!Files.exists(source)) continue;
            try {
                return new Loaded(NotebookNbt.read(NbtIo.readCompressed(source, NbtAccounter.unlimitedHeap())), source == file ? null : Problem.BACKUP_USED);
            } catch (NotebookNbt.NewerVersion e) {
                LOGGER.error("{} is from a newer version of Buildbook", source, e);
                readOnly.put(server, true);
                return empty(Problem.NEWER_VERSION);
            } catch (Exception e) {
                LOGGER.error("{} is damaged", source, e);
                try {
                    Files.move(source, beside(source, ".broken-" + System.currentTimeMillis()));
                } catch (IOException e2) {
                    LOGGER.error("{} could not be renamed", source, e2);
                    readOnly.put(server, false);
                }
            }
        }
        return empty(Problem.UNREADABLE);
    }

    /** False if it did not work. */
    public boolean save(String server, Notebook notebook) {
        return save(server, NotebookNbt.write(notebook));
    }

    /** What {@link NotebookNbt#write} has made. */
    public boolean save(String server, CompoundTag tag) {
        Boolean known = readOnly.get(server);
        if (known != null) return known;
        Path file = file(server);
        try {
            Files.createDirectories(folder);
            Path temporary = beside(file, ".tmp");
            NbtIo.writeCompressed(tag, temporary);
            if (Files.exists(file)) Files.copy(file, beside(file, ".bak"), StandardCopyOption.REPLACE_EXISTING);
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            LOGGER.error("{} could not be written", file, e);
            return false;
        }
    }

    private static Path beside(Path file, String ending) {
        return file.resolveSibling(file.getFileName() + ending);
    }

    Path file(String server) {
        String readable = server.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9.-]+", "_");
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(server.getBytes(StandardCharsets.UTF_8));
            return folder.resolve(readable.substring(0, Math.min(40, readable.length())) + "-" + HexFormat.of().formatHex(Arrays.copyOf(hash, 4)) + ".dat");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
