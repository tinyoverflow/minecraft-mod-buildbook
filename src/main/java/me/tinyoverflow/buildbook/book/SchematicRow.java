package me.tinyoverflow.buildbook.book;

import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookIcon;
import me.tinyoverflow.bookbinder.api.Pen;
import me.tinyoverflow.bookbinder.api.SearchQuery;
import me.tinyoverflow.bookbinder.api.TextLayout;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.Length;
import me.tinyoverflow.buildbook.Numbers;
import me.tinyoverflow.buildbook.schematic.SchematicFiles;

/** Folders have an arrow and the number of schematics in them. What is inside of them is further to the right. */
final class SchematicRow extends BookWidget {
    private static final int STEP = 9;
    /** Even deeper there would be no space for the names. */
    private static final int DEEPEST = 6;

    private final SchematicFiles.Entry entry;
    private final SchematicsPage page;

    SchematicRow(SchematicFiles.Entry entry, SchematicsPage page) {
        super(new Area(0, 0, 120, 16));
        this.entry = entry;
        this.page = page;
        setWidth(Length.FILL);
        setHeight(Length.FILL);
    }

    @Override
    public void draw(Pen pen, float delta) {
        Area area = getArea();
        var colors = pen.getColors();
        int x = area.x() + 4 + Math.min(DEEPEST, SchematicTree.depthOf(entry)) * STEP;
        int middle = area.y() + area.h() / 2;
        int right = area.x() + area.w() - 5;
        if (entry.folder()) {
            var arrow = page.isOpen(entry) ? BookIcon.ARROW : BookIcon.NEXT;
            pen.icon(arrow, x + (5 - arrow.getWidth()) / 2, middle - arrow.getHeight() / 2, colors.muted());
            String count = Numbers.format(page.countFiles(entry));
            pen.textRight(count, right, middle - 4, colors.muted(), colors.shadow());
            right -= pen.measure(count) + 4;
        }
        x += STEP;
        var icon = entry.folder() ? BookIcon.FOLDER : BookIcon.CUBE;
        pen.icon(icon, x, middle - icon.getHeight() / 2, entry.folder() ? colors.number() : colors.muted());
        x += 13;
        pen.marked(TextLayout.fit(SchematicTree.nameOf(entry), right - x, pen::measure), x, middle - 4, colors.text(), colors.shadow(), SearchQuery.of(page.getQuery()));
    }
}
