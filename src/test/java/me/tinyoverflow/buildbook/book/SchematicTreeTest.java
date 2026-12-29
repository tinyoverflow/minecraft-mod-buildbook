package me.tinyoverflow.buildbook.book;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import me.tinyoverflow.bookbinder.api.SearchQuery;
import me.tinyoverflow.buildbook.schematic.SchematicFiles.Entry;
import org.junit.jupiter.api.Test;

class SchematicTreeTest {
    private static final List<Entry> ALL = Stream.of("Attic.nbt", "Houses/", "Houses/Barn.nbt", "Houses/Old/", "Houses/Old/Mill.nbt", "Ships/", "Tower.nbt")
        .map(it -> it.endsWith("/") ? new Entry(it.substring(0, it.length() - 1), true, 0, 0) : new Entry(it, false, 1, it.length())).toList();

    private static List<String> rows(String query, String... open) {
        return SchematicTree.rows(ALL, Set.of(open)::contains, SearchQuery.of(query), Comparator.comparing(SchematicTree::nameOf), Comparator.<String>naturalOrder()).stream().map(Entry::path).toList();
    }

    @Test
    void foldersComeFirst() {
        assertEquals(List.of("Houses", "Ships", "Attic.nbt", "Tower.nbt"), rows(""));
        assertEquals(List.of("Houses", "Houses/Old", "Houses/Barn.nbt", "Ships", "Attic.nbt", "Tower.nbt"), rows("", "Houses"));
        // The outer one is closed.
        assertEquals(List.of("Houses", "Ships", "Attic.nbt", "Tower.nbt"), rows("", "Houses/Old"));
    }

    @Test
    void searchingOpensFolders() {
        assertEquals(List.of("Houses", "Houses/Old", "Houses/Old/Mill.nbt"), rows("mill"));
        assertEquals(List.of("Ships"), rows("ships"));
        assertEquals(List.of(), rows("castle"));
    }

    @Test
    void countsFilesInAllFolders() {
        assertEquals(2, SchematicTree.countFiles(ALL, "Houses"));
        assertEquals(0, SchematicTree.countFiles(ALL, "Ships"));
        assertEquals(2, SchematicTree.depthOf(ALL.get(4)));
        assertEquals("Mill", SchematicTree.nameOf(ALL.get(4)));
    }
}
