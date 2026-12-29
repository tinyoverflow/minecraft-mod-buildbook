package me.tinyoverflow.buildbook.store;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MovedFilesTest {
    @TempDir
    private Path folder;

    private String find(String path, String... there) throws IOException {
        return MovedFiles.find(MovedFiles.read(folder.resolve("a/moved.json")), path, List.of(there)::contains);
    }

    private void move(String from, String to) throws IOException { MovedFiles.add(folder.resolve("a/moved.json"), from, to); }

    @Test
    void followsAllMoves() throws IOException {
        move("Mill.nbt", "Houses/Mill.nbt");
        move("Houses", "Homes");
        move("Homes/Mill.nbt", "Homes/Windmill.nbt");
        assertEquals("Homes/Windmill.nbt", find("Mill.nbt", "Homes/Windmill.nbt"));
        assertEquals("Homes/Barn.nbt", find("Houses/Barn.nbt", "Homes/Barn.nbt"));
        assertEquals("Housestwo/Barn.nbt", find("Housestwo/Barn.nbt", "Homes/Barn.nbt"));
        assertEquals("Mill.nbt", find("Mill.nbt"));
    }

    @Test
    void aSecondFileCanHaveTheSameName() throws IOException {
        move("A.nbt", "B.nbt");
        move("A.nbt", "C.nbt");
        assertEquals("C.nbt", find("A.nbt", "C.nbt"));
    }

    @Test
    void brokenFilesAreIgnored() throws IOException {
        Files.createDirectories(folder.resolve("a"));
        for (String it : List.of("", "{", "{}", "[null,{}]")) {
            Files.writeString(folder.resolve("a/moved.json"), it);
            assertEquals("A.nbt", find("A.nbt", "B.nbt"), it);
        }
        move("A.nbt", "B.nbt");
        assertEquals("B.nbt", find("A.nbt", "B.nbt"));
    }
}
