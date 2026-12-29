package me.tinyoverflow.buildbook.book;

import java.util.function.Supplier;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookIcon;
import me.tinyoverflow.bookbinder.api.Pen;
import me.tinyoverflow.bookbinder.api.SearchQuery;
import me.tinyoverflow.bookbinder.api.SegmentedBar;
import me.tinyoverflow.bookbinder.api.TextLayout;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.Length;
import me.tinyoverflow.buildbook.ItemIds;
import me.tinyoverflow.buildbook.Names;
import me.tinyoverflow.buildbook.Progress;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.core.Project;
import net.minecraft.network.chat.Component;

/** The one on the note has a check mark, and those in the archive a box. */
final class ProjectRow extends BookWidget {
    private final Project project;
    private final Supplier<Component> query;
    private final SegmentedBar bar = new SegmentedBar();

    ProjectRow(Project project, Supplier<Component> query) {
        super(new Area(0, 0, 120, 24));
        this.project = project;
        this.query = query;
        setWidth(Length.FILL);
        setHeight(Length.FILL);
    }

    @Override
    public void draw(Pen pen, float delta) {
        Area area = getArea();
        var colors = pen.getColors();
        var amounts = Progress.of(project);
        int x = area.x() + 25;
        int right = area.x() + area.w() - 5;
        pen.getGraphics().fakeItem(ItemIds.icon(Names.icon(project)), area.x() + 4, area.y() + 4);
        String percent = amounts.percent() + " %";
        pen.textRight(percent, right, area.y() + 4, colors.muted(), colors.shadow());
        String name = TextLayout.fit(Names.of(project).getString(), right - x - (project.isArchived() ? pen.measure("100 %") : pen.measure(percent)) - 18, pen::measure);
        pen.marked(name, x, area.y() + 4, project.isArchived() ? colors.muted() : colors.text(), colors.shadow(), SearchQuery.of(query.get().getString()));
        // All of them below each other, no matter how long the name and the number are.
        if (project.isArchived()) pen.icon(BookIcon.ARCHIVE, right - pen.measure("100 %") - 13, area.y() + 4, colors.muted());
        else if (Session.getShown().isPinned() && project == Session.getShown().getActive()) pen.icon(BookIcon.CHECK, x + pen.measure(name) + 4, area.y() + 5, pen.getSkin().getYes());
        bar.setSegments(Rows.segments(amounts));
        bar.draw(pen.getGraphics(), x, area.y() + 16, area.w() - 30, 5);
    }
}
