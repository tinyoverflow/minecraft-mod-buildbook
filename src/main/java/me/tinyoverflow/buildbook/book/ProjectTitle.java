package me.tinyoverflow.buildbook.book;

import java.util.List;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookIcon;
import me.tinyoverflow.bookbinder.api.Pen;
import me.tinyoverflow.bookbinder.api.TextLayout;
import me.tinyoverflow.bookbinder.api.widget.Align;
import me.tinyoverflow.bookbinder.api.widget.BookOverlay;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.ChoiceSheet;
import me.tinyoverflow.bookbinder.api.widget.Length;
import me.tinyoverflow.buildbook.Announcer;
import me.tinyoverflow.buildbook.Names;
import me.tinyoverflow.buildbook.Progress;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.core.Project;
import net.minecraft.network.chat.Component;

/** Looks like the heading of a page. With a gap of 6 below it, the rest starts where it does on a page with a heading. */
final class ProjectTitle extends BookWidget {
    private static final int LINE = 122;
    private List<Project> projects = List.of();
    private final BookOverlay sheet = ChoiceSheet.of(() -> new Area(getArea().x() + (getArea().w() - LINE) / 2, getArea().y() + 15, LINE, 0), Align.CENTER, this::projects,
        Names::of, null, it -> it == Session.getShown().getActive(), ProjectTitle::activate);

    ProjectTitle() {
        super(new Area(0, 0, LINE, 16));
        setWidth(Length.FILL);
    }

    private List<Project> projects() {
        var now = Session.getShown().getOpen();
        if (!now.equals(projects)) projects = now;
        return projects;
    }

    private static void activate(Project project) {
        Session.getShown().setActive(project);
        Announcer.skip();
        Session.changed();
    }

    @Override
    public void draw(Pen pen, float delta) {
        Area area = getArea();
        var colors = pen.getColors();
        if (projects().isEmpty()) {
            pen.heading(Component.translatable("buildbook.note").getString(), area.x() + area.w() / 2);
            return;
        }
        Project project = Session.getShown().getActive();
        String name = TextLayout.fit(Names.of(project).getString(), area.w() - 20, pen::measure);
        int width = pen.measure(name) + 3 + BookIcon.ARROW.getWidth();
        int x = area.x() + (area.w() - width) / 2;
        boolean hovered = pen.hovers(area);
        pen.text(name, x, area.y() + 3, colors.heading(), colors.shadow());
        pen.icon(BookIcon.ARROW, x + width - BookIcon.ARROW.getWidth(), area.y() + 5, hovered ? colors.heading() : colors.muted());
        pen.line(area.x() + (area.w() - LINE) / 2 - 1, area.y() + 13, LINE, colors.line());
        if (hovered) pen.setTooltip(List.of(Component.translatable("buildbook.switch"), Component.translatable("buildbook.percent", Progress.of(project).percent()).withStyle(net.minecraft.ChatFormatting.GRAY)));
    }

    @Override
    public boolean click(double x, double y, boolean doubleClick) {
        if (projects().isEmpty()) return false;
        sheet.open();
        return true;
    }

    @Override
    public BookOverlay getOverlay() { return sheet; }
}
