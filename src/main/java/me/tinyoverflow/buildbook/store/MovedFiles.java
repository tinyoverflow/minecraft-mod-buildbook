package me.tinyoverflow.buildbook.store;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import me.tinyoverflow.buildbook.Buildbook;
import me.tinyoverflow.buildbook.schematic.SchematicFiles;
import net.fabricmc.loader.api.FabricLoader;

/** Where schematics are now that the player has renamed or moved. The projects of other servers only hear of it when they are opened. */
public final class MovedFiles {
    private static final int MOST = 500;

    /** Of a file, or of a folder with everything in it. */
    record Move(String from, String to) {
        String apply(String path) {
            if (path.equals(from)) return to;
            return path.startsWith(from + "/") ? to + path.substring(from.length()) : path;
        }
    }

    private MovedFiles() {}

    private static Path getFile() { return FabricLoader.getInstance().getGameDir().resolve(Buildbook.ID).resolve("moved.json"); }

    /** Where a file is after one move. */
    public static String follow(String path, String from, String to) { return new Move(from, to).apply(path); }

    /** Where a file that is missing is now. The same path if nobody knows. */
    public static String find(String path) { return find(read(getFile()), path, SchematicFiles::exists); }

    /** The first moves may be about another file that had the same name before. */
    static String find(List<Move> moves, String path, Predicate<String> exists) {
        for (int first = 0; first < moves.size(); first++) {
            String now = path;
            for (Move it : moves.subList(first, moves.size())) now = it.apply(now);
            if (!now.equals(path) && exists.test(now)) return now;
        }
        return path;
    }

    public static void add(String from, String to) {
        try {
            add(getFile(), from, to);
        } catch (IOException e) {
            Buildbook.LOGGER.error("The new place of {} could not be written down", from, e);
        }
    }

    static void add(Path file, String from, String to) throws IOException {
        var moves = new ArrayList<>(read(file));
        moves.add(new Move(from, to));
        Files.createDirectories(file.getParent());
        Path part = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(part, new Gson().toJson(moves.subList(Math.max(0, moves.size() - MOST), moves.size())));
        Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
    }

    static List<Move> read(Path file) {
        if (!Files.isRegularFile(file)) return List.of();
        try {
            Move[] moves = new Gson().fromJson(Files.readString(file), Move[].class);
            return moves == null ? List.of() : java.util.Arrays.stream(moves).filter(it -> it != null && it.from != null && it.to != null).toList();
        } catch (IOException | JsonParseException e) {
            Buildbook.LOGGER.error("{} cannot be read", file, e);
            return List.of();
        }
    }
}
