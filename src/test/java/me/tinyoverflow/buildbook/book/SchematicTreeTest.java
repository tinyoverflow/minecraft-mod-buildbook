package me.tinyoverflow.buildbook.book;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import me.tinyoverflow.buildbook.schematic.SchematicFiles.Entry;
import org.junit.jupiter.api.Test;

class SchematicTreeTest {
    private static final List<Entry> ALL = Stream.of("Attic.nbt", "Houses/", "Houses/Barn.nbt", "Houses/Old/", "Houses/Old/Mill.nbt", "Ships/", "Tower.nbt")
        .map(it -> it.endsWith("/") ? new Entry(it.substring(0, it.length() - 1), true, 0, 0) : new Entry(it, false, 1, it.length())).toList();

    private static String print(List<SchematicTree.Node> nodes) {
        return nodes.stream().map(it -> it.getName() + (it.isFolder() ? it.countFiles() + "(" + print(it.getChildren()) + ")" : "")).collect(Collectors.joining(" "));
    }

    @Test
    void foldersComeFirst() {
        assertEquals("Houses2(Old1(Mill) Barn) Ships0() Attic Tower", print(SchematicTree.of(ALL, Comparator.comparing(SchematicTree::nameOf), Comparator.<String>naturalOrder())));
        // The order is only for the files.
        assertEquals("Houses2(Old1(Mill) Barn) Ships0() Tower Attic", print(SchematicTree.of(ALL, Comparator.comparing(SchematicTree::nameOf).reversed(), Comparator.<String>naturalOrder())));
    }

    @Test
    void countsFilesInAllFolders() {
        assertEquals(2, SchematicTree.countFiles(ALL, "Houses"));
        assertEquals(0, SchematicTree.countFiles(ALL, "Ships"));
        assertEquals("Mill", SchematicTree.nameOf(ALL.get(4)));
    }
}
