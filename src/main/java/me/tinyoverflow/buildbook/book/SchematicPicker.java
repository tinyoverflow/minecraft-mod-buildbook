package me.tinyoverflow.buildbook.book;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.widget.Column;
import me.tinyoverflow.bookbinder.api.widget.EntryView;
import me.tinyoverflow.bookbinder.api.widget.Length;
import me.tinyoverflow.bookbinder.api.widget.Popover;
import me.tinyoverflow.bookbinder.api.widget.SearchField;
import me.tinyoverflow.buildbook.schematic.SchematicFiles;
import net.minecraft.network.chat.Component;

/** All files with a schematic, and a field to search in them. */
final class SchematicPicker {
    private final Popover popover;
    private final EntryView<String> list;
    private final SearchField search;
    private final Filtered<String> found = new Filtered<>(it -> new String[] {it}, it -> true, List.of());
    private List<String> files = List.of();

    /** @param chosen gets the path of the file */
    SchematicPicker(Supplier<Area> place, Consumer<String> chosen) {
        var self = new Popover[1];
        list = new EntryView<>(SchematicPicker::entry, file -> {
            if (file == null) return;
            self[0].close();
            chosen.accept(file);
        });
        list.setHint(() -> Component.translatable(files.isEmpty() ? "buildbook.schematics.empty" : "bookbinder.search.none"), () -> Component.translatable(files.isEmpty() ? "buildbook.schematics.empty.text" : "bookbinder.search.other"));
        list.setHeight(Length.FILL);
        list.setWidth(Length.FILL);
        search = new SearchField(Component.translatable("buildbook.schematics.search"), query -> find());
        search.setWidth(Length.FILL);
        popover = self[0] = new Popover(new Column(4).add(search).add(list).setHeight(Length.FILL)).setPadding(6).setPlace(place).setPrepare(() -> {
            files = SchematicFiles.list();
            found.reset();
            search.setText("");
            list.setSelected(null);
            find();
        });
    }

    private void find() {
        found.setQuery(search.getText());
        list.setQuery(search.getQuery());
        list.setEntries(found.of(files));
    }

    private static EntryView.Entry entry(String file) {
        var entry = EntryView.Entry.of(Component.literal(SchematicFiles.nameOf(file)));
        int folder = file.lastIndexOf('/');
        return entry.withLine(Component.literal(folder < 0 ? file.substring(file.lastIndexOf('.')) : file.substring(0, folder))).withTooltip(List.of(Component.literal(file)));
    }

    Popover getPopover() { return popover; }
}
