package me.tinyoverflow.buildbook.schematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SchematicFilesTest {
    @TempDir
    private Path game;
    private Path folder;

    @BeforeEach
    void create() throws IOException {
        folder = game.resolve("schematics");
        for (String it : List.of("Tower.litematic", "notes.txt", "Houses/Mill.schem", "Houses/Old/Barn.nbt")) {
            Files.createDirectories(folder.resolve(it).getParent());
            Files.writeString(folder.resolve(it), it);
        }
        Files.createDirectories(folder.resolve("Empty"));
        Files.writeString(game.resolve("options.txt"), "secret");
    }

    private List<String> paths() { return SchematicFiles.entries(folder).stream().map(SchematicFiles.Entry::path).toList(); }

    @Test
    void foldersAreListedToo() {
        assertEquals(List.of("Empty", "Houses", "Houses/Mill.schem", "Houses/Old", "Houses/Old/Barn.nbt", "Tower.litematic"), paths());
        assertTrue(SchematicFiles.entries(folder).getFirst().folder());
        assertEquals("Tower.litematic".length(), SchematicFiles.entries(folder).getLast().size());
        assertEquals(List.of(), SchematicFiles.entries(game.resolve("nothing")));
    }

    @Test
    void filesKeepTheirEnding() throws IOException {
        assertEquals("Houses/Wind_mill.v2.schem", SchematicFiles.rename(folder, "Houses/Mill.schem", "Wind/mill.v2"));
        assertEquals("Homes", SchematicFiles.rename(folder, "Houses", "Homes"));
        assertTrue(paths().contains("Homes/Wind_mill.v2.schem"));
        assertEquals("Tower.litematic", SchematicFiles.rename(folder, "Tower.litematic", "Tower"));
    }

    @Test
    void nothingIsReplaced() throws IOException {
        Files.writeString(folder.resolve("Houses/Tower.litematic"), "other");
        assertThrows(FileAlreadyExistsException.class, () -> SchematicFiles.move(folder, "Tower.litematic", "Houses"));
        assertThrows(FileAlreadyExistsException.class, () -> SchematicFiles.rename(folder, "Houses", "Empty"));
        assertEquals("other", Files.readString(folder.resolve("Houses/Tower.litematic")));
    }

    @Test
    void filesAndFoldersCanBeMoved() throws IOException {
        assertEquals("Empty/Tower.litematic", SchematicFiles.move(folder, "Tower.litematic", "Empty"));
        assertEquals("Empty/Houses", SchematicFiles.move(folder, "Houses", "Empty"));
        assertEquals("Old", SchematicFiles.move(folder, "Empty/Houses/Old", ""));
        assertTrue(paths().containsAll(List.of("Empty/Houses/Mill.schem", "Old/Barn.nbt")));
        assertThrows(IOException.class, () -> SchematicFiles.move(folder, "Empty", "Empty/Houses"));
    }

    @Test
    void newFoldersGetANumber() throws IOException {
        assertEquals("Empty (2)", SchematicFiles.createFolder(folder, "", "Empty"));
        assertEquals("Houses/Empty", SchematicFiles.createFolder(folder, "Houses", "Empty"));
        assertEquals("New", SchematicFiles.createFolder(game.resolve("fresh"), "", "New"));
    }

    private Path outside(String path, String text) throws IOException {
        var file = game.resolve("Desktop").resolve(path);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, text);
    }

    @Test
    void filesFromOutsideAreCopied() throws IOException {
        var tower = outside("Tower.litematic", "another one");
        var added = SchematicFiles.add(folder, List.of(tower, outside("photo.png", "?"), outside("Boat.SCHEM", "boat")), "");
        assertEquals(new SchematicFiles.Added(List.of("Tower (2).litematic", "Boat.SCHEM"), 2, 1), added);
        assertEquals("another one", Files.readString(folder.resolve("Tower (2).litematic")));
        assertEquals("Tower.litematic", Files.readString(folder.resolve("Tower.litematic")));
        assertTrue(Files.exists(tower));
        // The same one again.
        assertEquals(List.of("Tower (2).litematic"), SchematicFiles.add(folder, List.of(tower), "").paths());
        assertEquals(List.of("Houses/Old/Tower.litematic"), SchematicFiles.add(folder, List.of(tower), "Houses/Old").paths());
        try (var all = Files.walk(folder)) {
            assertTrue(all.noneMatch(it -> it.toString().endsWith(".part")));
        }
    }

    @Test
    void foldersFromOutsideKeepWhatIsInThem() throws IOException {
        outside("Houses/Inn.schem", "inn");
        outside("Houses/Farm/Stable.nbt", "stable");
        outside("Houses/Farm/readme.txt", "?");
        outside("Photos/me.png", "?");
        var added = SchematicFiles.add(folder, List.of(game.resolve("Desktop/Houses"), game.resolve("Desktop/Photos")), "");
        assertEquals(new SchematicFiles.Added(List.of("Houses (2)"), 2, 1), added);
        assertTrue(paths().containsAll(List.of("Houses (2)/Inn.schem", "Houses (2)/Farm/Stable.nbt")));
        assertFalse(Files.exists(folder.resolve("Houses (2)/Farm/readme.txt")) || Files.exists(folder.resolve("Photos")));
    }

    @Test
    void whatIsInsideAlreadyIsNotCopied() throws IOException {
        var before = paths();
        assertEquals(new SchematicFiles.Added(List.of("Houses/Mill.schem", "Houses"), 3, 0), SchematicFiles.add(folder, List.of(folder.resolve("Houses/Mill.schem"), folder.resolve("Houses")), "Empty"));
        // The folder around it has nothing else.
        assertEquals(new SchematicFiles.Added(List.of(), 0, 1), SchematicFiles.add(folder, List.of(game), ""));
        assertEquals(before, paths());
        assertThrows(IOException.class, () -> SchematicFiles.add(folder, List.of(outside("a.nbt", "a")), ".."));
    }

    @Test
    void onlyEmptyFoldersAreDeleted() throws IOException {
        assertThrows(DirectoryNotEmptyException.class, () -> SchematicFiles.delete(folder, "Houses"));
        SchematicFiles.delete(folder, "Empty");
        SchematicFiles.delete(folder, "Tower.litematic");
        assertFalse(paths().contains("Empty") || paths().contains("Tower.litematic"));
    }

    @Test
    void nothingOutsideIsTouched() {
        for (String it : List.of("../options.txt", "Houses/../../options.txt", "", ".")) {
            assertThrows(IOException.class, () -> SchematicFiles.delete(folder, it), it);
            assertThrows(IOException.class, () -> SchematicFiles.rename(folder, it, "x"), it);
            assertThrows(IOException.class, () -> SchematicFiles.move(folder, it, "Empty"), it);
        }
        assertThrows(IOException.class, () -> SchematicFiles.move(folder, "Tower.litematic", ".."));
        assertThrows(IOException.class, () -> SchematicFiles.createFolder(folder, "..", "x"));
        assertTrue(Files.exists(game.resolve("options.txt")));
    }
}
