package me.tinyoverflow.buildbook.book;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import me.tinyoverflow.bookbinder.api.SearchQuery;
import me.tinyoverflow.buildbook.schematic.SchematicFiles;
import me.tinyoverflow.buildbook.schematic.SchematicFiles.Entry;

/** Which files and folders are below each other. */
final class SchematicTree {
    private SchematicTree() {}

    static String nameOf(Entry entry) {
        return entry.folder() ? entry.path().substring(entry.path().lastIndexOf('/') + 1) : SchematicFiles.nameOf(entry.path());
    }

    /** In how many folders it is. */
    static int depthOf(Entry entry) { return (int) entry.path().chars().filter(it -> it == '/').count(); }

    static boolean isInside(String path, String folder) { return path.startsWith(folder + "/"); }

    static int countFiles(List<Entry> all, String folder) {
        return (int) all.stream().filter(it -> !it.folder() && isInside(it.path(), folder)).count();
    }

    /**
     * The folders always come first. While the player searches, all folders with something in them are open.
     *
     * @param open whether the content of a folder is shown
     * @param order of the files
     */
    static List<Entry> rows(List<Entry> all, Predicate<String> open, SearchQuery query, Comparator<Entry> order, Comparator<? super String> names) {
        var wanted = new HashSet<String>();
        for (Entry it : all) {
            if (!query.isEmpty() && !query.matches(nameOf(it))) continue;
            for (String path = it.path(); !path.isEmpty(); path = SchematicFiles.folderOf(path)) wanted.add(path);
        }
        Map<String, List<Entry>> inside = new HashMap<>();
        for (Entry it : all) if (wanted.contains(it.path())) inside.computeIfAbsent(SchematicFiles.folderOf(it.path()), key -> new ArrayList<>()).add(it);
        var folders = Comparator.comparing(SchematicTree::nameOf, names);
        inside.values().forEach(list -> list.sort((a, b) -> a.folder() != b.folder() ? a.folder() ? -1 : 1 : (a.folder() ? folders : order).compare(a, b)));
        var rows = new ArrayList<Entry>();
        add(rows, inside, "", query.isEmpty() ? open : it -> true);
        return List.copyOf(rows);
    }

    private static void add(List<Entry> rows, Map<String, List<Entry>> inside, String folder, Predicate<String> open) {
        for (Entry it : inside.getOrDefault(folder, List.of())) {
            rows.add(it);
            if (it.folder() && open.test(it.path())) add(rows, inside, it.path(), open);
        }
    }
}
