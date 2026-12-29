package me.tinyoverflow.buildbook.schematic;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.ref.SoftReference;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import me.tinyoverflow.buildbook.Buildbook;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Util;

/** The files that the player has saved, in the same folder as those of Litematica. They are only known by their path inside of it. */
public final class SchematicFiles {
    private static final int DEEPEST = 8;
    private static final int MOST = 5000;

    /** The last one, because it is needed again as soon as the player has placed it. */
    private record Last(Path file, FileTime modified, SoftReference<Schematic> schematic) {}

    private static volatile Last last;

    private SchematicFiles() {}

    public static Path getFolder() { return FabricLoader.getInstance().getGameDir().resolve("schematics"); }

    /** Sorted by path, with / between the folders. */
    public static List<String> list() { return list(getFolder()); }

    static List<String> list(Path folder) {
        if (!Files.isDirectory(folder)) return List.of();
        try (var files = Files.walk(folder, DEEPEST, FileVisitOption.FOLLOW_LINKS)) {
            return files.filter(SchematicFiles::canBeRead).limit(MOST).map(it -> folder.relativize(it).toString().replace('\\', '/'))
                .sorted(String.CASE_INSENSITIVE_ORDER).toList();
        } catch (IOException | UncheckedIOException e) {
            Buildbook.LOGGER.error("The folder with the schematics cannot be read", e);
            return List.of();
        }
    }

    private static boolean canBeRead(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return SchematicReader.ENDINGS.stream().anyMatch(name::endsWith) && Files.isRegularFile(file);
    }

    /** The file without its folders and its ending. */
    public static String nameOf(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    /** In the background. */
    public static CompletableFuture<Schematic> read(String path) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                Path file = find(getFolder(), path);
                var modified = Files.getLastModifiedTime(file);
                Last known = last;
                if (known != null && known.file.equals(file) && known.modified.equals(modified) && known.schematic.get() instanceof Schematic it) return it;
                var schematic = SchematicReader.read(file);
                last = new Last(file, modified, new SoftReference<>(schematic));
                return schematic;
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }, Util.backgroundExecutor());
    }

    /**
     * In the background.
     *
     * @param trims whether empty space at the edges is left out
     * @return the name of the file
     */
    public static CompletableFuture<String> save(String name, Capture capture, boolean trims) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return SchematicWriter.write(getFolder(), name, capture.toSchematic(trims));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }, Util.backgroundExecutor());
    }

    /** Never outside of the folder. */
    static Path find(Path folder, String path) throws IOException {
        Path file = folder.resolve(path).normalize();
        if (!file.startsWith(folder.normalize())) throw new IOException(path + " is not a schematic");
        return file;
    }
}
