package me.tinyoverflow.buildbook.book;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import me.tinyoverflow.buildbook.Numbers;
import me.tinyoverflow.buildbook.schematic.SchematicFiles;
import me.tinyoverflow.buildbook.schematic.SchematicFiles.Entry;

/** Which files are in which folders. */
public final class SchematicTree {
    private SchematicTree() {}

    static String nameOf(Entry entry) {
        return entry.folder() ? entry.path().substring(entry.path().lastIndexOf('/') + 1) : SchematicFiles.nameOf(entry.path());
    }

    static boolean isInside(String path, String folder) { return path.startsWith(folder + "/"); }

    static int countFiles(List<Entry> all, String folder) {
        return (int) all.stream().filter(it -> !it.folder() && isInside(it.path(), folder)).count();
    }

    /** A file or a folder. The same path is the same node, no matter what is in it. */
    public static final class Node {
        private final Entry entry;
        private final List<Node> children;
        private final int files;

        private Node(Entry entry, List<Node> children) {
            this.entry = entry;
            this.children = children;
            files = children.stream().mapToInt(it -> it.isFolder() ? it.files : 1).sum();
        }

        /** Only to find the real one. */
        static Node at(String path) { return new Node(new Entry(path, true, 0, 0), List.of()); }

        Entry getEntry() { return entry; }
        public String getPath() { return entry.path(); }
        public String getName() { return nameOf(entry); }
        public boolean isFolder() { return entry.folder(); }
        public List<Node> getChildren() { return children; }
        int countFiles() { return files; }
        /** How many files are in it and in the folders in it. */
        public String getCount() { return isFolder() ? Numbers.format(files) : ""; }

        @Override public boolean equals(Object other) { return other instanceof Node it && it.getPath().equals(getPath()); }
        @Override public int hashCode() { return getPath().hashCode(); }
        @Override public String toString() { return getPath(); }
    }

    /**
     * What is not in a folder. The folders always come first.
     *
     * @param order of the files
     */
    static List<Node> of(List<Entry> all, Comparator<Entry> order, Comparator<? super String> names) {
        Map<String, List<Entry>> inside = new HashMap<>();
        for (Entry it : all) inside.computeIfAbsent(SchematicFiles.folderOf(it.path()), key -> new ArrayList<>()).add(it);
        var folders = Comparator.comparing(SchematicTree::nameOf, names);
        inside.values().forEach(list -> list.sort((a, b) -> a.folder() != b.folder() ? a.folder() ? -1 : 1 : (a.folder() ? folders : order).compare(a, b)));
        return nodes(inside, "");
    }

    private static List<Node> nodes(Map<String, List<Entry>> inside, String folder) {
        return inside.getOrDefault(folder, List.of()).stream().map(it -> new Node(it, it.folder() ? nodes(inside, it.path()) : List.of())).toList();
    }
}
