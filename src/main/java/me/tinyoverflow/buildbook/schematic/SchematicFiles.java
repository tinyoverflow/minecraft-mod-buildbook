package me.tinyoverflow.buildbook.schematic;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.ref.SoftReference;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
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

    /**
     * A file or a folder.
     *
     * @param path with / between the folders
     * @param size in bytes, 0 for a folder
     * @param modified in milliseconds, 0 for a folder
     */
    public record Entry(String path, boolean folder, long size, long modified) {}

    private static volatile Last last;

    private SchematicFiles() {}

    public static Path getFolder() { return FabricLoader.getInstance().getGameDir().resolve("schematics"); }

    /** All files and folders inside, also empty ones, sorted by path. */
    public static List<Entry> entries() { return entries(getFolder()); }

    static List<Entry> entries(Path folder) {
        if (!Files.isDirectory(folder)) return List.of();
        var all = new ArrayList<Entry>();
        try {
            // Unlike a stream, it goes on after a folder that cannot be opened.
            Files.walkFileTree(folder, EnumSet.of(FileVisitOption.FOLLOW_LINKS), DEEPEST, new SimpleFileVisitor<>() {
                private void add(Path file, BasicFileAttributes about) {
                    all.add(new Entry(relative(folder, file), about.isDirectory(), about.isDirectory() ? 0 : about.size(), about.isDirectory() ? 0 : about.lastModifiedTime().toMillis()));
                }

                @Override
                public FileVisitResult preVisitDirectory(Path inside, BasicFileAttributes about) {
                    if (!inside.equals(folder)) add(inside, about);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes about) {
                    if (canBeRead(file)) add(file, about);
                    return all.size() < MOST ? FileVisitResult.CONTINUE : FileVisitResult.TERMINATE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException e) { return FileVisitResult.CONTINUE; }

                @Override
                public FileVisitResult postVisitDirectory(Path inside, IOException e) { return FileVisitResult.CONTINUE; }
            });
        } catch (IOException e) {
            Buildbook.LOGGER.error("The folder with the schematics cannot be read", e);
        }
        all.sort(Comparator.comparing(Entry::path, String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(all);
    }

    private static String relative(Path folder, Path file) { return folder.relativize(file).toString().replace('\\', '/'); }

    /** Whether there is a file with a schematic. */
    public static boolean exists(String path) {
        try {
            return Files.isRegularFile(find(getFolder(), path));
        } catch (IOException e) {
            return false;
        }
    }

    /** The folder something is in, empty if it is not in one. */
    public static String folderOf(String path) { return path.substring(0, Math.max(0, path.lastIndexOf('/'))); }

    /**
     * Files keep their ending.
     *
     * @return the new path
     * @throws java.nio.file.FileAlreadyExistsException if there is something with that name already
     */
    public static String rename(String path, String name) throws IOException { return rename(getFolder(), path, name); }

    static String rename(Path folder, String path, String name) throws IOException {
        Path file = find(folder, path);
        String ending = Files.isDirectory(file) ? "" : path.substring(path.lastIndexOf('.'));
        return move(folder, file, file.resolveSibling(SchematicWriter.fileName(name) + ending));
    }

    /**
     * Puts a file or a folder into another folder.
     *
     * @param target empty for the outermost one
     * @return the new path
     * @throws java.nio.file.FileAlreadyExistsException if there is something with that name already
     */
    public static String move(String path, String target) throws IOException { return move(getFolder(), path, target); }

    static String move(Path folder, String path, String target) throws IOException {
        Path file = find(folder, path);
        Path into = target.isEmpty() ? folder.normalize() : find(folder, target);
        if (into.startsWith(file)) throw new IOException(path + " cannot be inside of itself");
        return move(folder, file, into.resolve(file.getFileName()));
    }

    /** Without an option, Java never replaces what is there. */
    private static String move(Path folder, Path file, Path target) throws IOException {
        if (!target.equals(file)) Files.move(file, target);
        return relative(folder.normalize(), target);
    }

    /**
     * It gets a number if there is one with that name already.
     *
     * @param inside the folder around it, or empty
     * @return its path
     */
    public static String createFolder(String inside, String name) throws IOException { return createFolder(getFolder(), inside, name); }

    static String createFolder(Path folder, String inside, String name) throws IOException {
        Path around = inside.isEmpty() ? folder.normalize() : find(folder, inside);
        Files.createDirectories(around);
        String wanted = SchematicWriter.fileName(name);
        for (int i = 1; ; i++) {
            try {
                return relative(folder.normalize(), Files.createDirectory(around.resolve(i == 1 ? wanted : wanted + " (" + i + ")")));
            } catch (FileAlreadyExistsException e) {
                // The next number.
            }
        }
    }

    /** @throws java.nio.file.DirectoryNotEmptyException if there is still something in the folder */
    public static void delete(String path) throws IOException { delete(getFolder(), path); }

    static void delete(Path folder, String path) throws IOException {
        Files.delete(find(folder, path));
    }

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

    /** The file without its folders and its ending. Not for folders, there a dot belongs to the name. */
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
    public static CompletableFuture<String> save(String name, Capture capture, boolean trims, SchematicFormat format) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return SchematicWriter.write(getFolder(), name, capture.toSchematic(trims), format);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }, Util.backgroundExecutor());
    }

    /** Never outside of the folder. */
    static Path find(Path folder, String path) throws IOException {
        Path file = folder.resolve(path).normalize();
        if (!file.startsWith(folder.normalize()) || file.equals(folder.normalize())) throw new IOException(path + " is not a schematic");
        return file;
    }
}
