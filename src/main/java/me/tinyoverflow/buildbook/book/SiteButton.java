package me.tinyoverflow.buildbook.book;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookIcon;
import me.tinyoverflow.bookbinder.api.ButtonStyle;
import me.tinyoverflow.bookbinder.api.Pen;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.bookbinder.api.widget.Align;
import me.tinyoverflow.bookbinder.api.widget.BookOverlay;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.ChoiceSheet;
import me.tinyoverflow.bookbinder.api.widget.Column;
import me.tinyoverflow.bookbinder.api.widget.IconButton;
import me.tinyoverflow.bookbinder.api.widget.Length;
import me.tinyoverflow.bookbinder.api.widget.Paragraph;
import me.tinyoverflow.bookbinder.api.widget.Popover;
import me.tinyoverflow.bookbinder.api.widget.Row;
import me.tinyoverflow.bookbinder.api.widget.TextButton;
import me.tinyoverflow.bookbinder.api.widget.TextLine;
import me.tinyoverflow.bookbinder.api.widget.TextStyle;
import me.tinyoverflow.buildbook.Numbers;
import me.tinyoverflow.buildbook.Progress;
import me.tinyoverflow.buildbook.compat.Schematics;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.site.SitePicker;
import me.tinyoverflow.buildbook.site.Sites;
import net.minecraft.network.chat.Component;

/** Green when a project has a site. A click offers nothing, a place in the world, and every schematic in this world. */
public final class SiteButton extends BookWidget {
    /** Without a placement it is one of the others. */
    private record Choice(Kind kind, Schematics.Placement placement) {}
    private enum Kind { NONE, ADJUST, CORNERS, MOVE, FILE, PLAN }

    private final Supplier<Project> project;
    private final BookOverlay sheet;
    private final Popover question;
    private final SchematicPicker files;
    private List<Choice> choices = List.of();
    private int before;

    SiteButton(Supplier<Project> project) {
        super(new Area(0, 0, IconButton.SIZE, IconButton.SIZE));
        this.project = project;
        sheet = ChoiceSheet.of(() -> new Area(getArea().x() + getArea().w() - 176, getArea().y() + 18, 176, 0), Align.START, () -> choices, this::name, this::line, this::isChosen, this::choose);
        files = new SchematicPicker(() -> AddButton.cover(getArea().x() + getArea().w() - 176, getArea().y() + 18), file -> SitePicker.place(project.get(), file));
        var self = new Popover[1];
        question = self[0] = new Popover(new Column(8)
            .add(new TextLine(() -> Component.translatable("buildbook.site")).setStyle(TextStyle.HEADING).setAlign(Align.CENTER).setWidth(Length.FILL))
            .add(new Paragraph(() -> Component.translatable("buildbook.site.before", Numbers.format(before))).setAlign(Align.CENTER))
            .add(new Row(6)
                .add(new TextButton(Component.translatable("buildbook.site.before.no"), ButtonStyle.NORMAL, () -> self[0].close()).setWidth(Length.FILL))
                .add(new TextButton(Component.translatable("buildbook.site.before.yes"), ButtonStyle.PRIMARY, () -> {
                    self[0].close();
                    Sites.includeBefore(project.get());
                }).setWidth(Length.FILL)))
            .setWidth(Length.fixed(190))).setCentered().setPadding(10);
    }

    private Component name(Choice choice) {
        return switch (choice.kind) {
            case NONE -> Component.translatable("buildbook.site.none");
            case ADJUST -> Component.translatable("buildbook.site.adjust");
            case CORNERS -> Component.translatable(isAdjustable() ? "buildbook.site.again" : "buildbook.site.corners");
            case MOVE -> Component.translatable("buildbook.site.move");
            case FILE -> Component.translatable(isMovable() ? "buildbook.site.file.other" : "buildbook.site.file");
            case PLAN -> Component.literal(choice.placement.name());
        };
    }

    private Component line(Choice choice) {
        return switch (choice.kind) {
            case NONE -> Component.translatable("buildbook.site.none.text");
            case ADJUST, CORNERS -> choice.kind == Kind.ADJUST == isAdjustable() && project.get().getSite() instanceof Site.Corners site ? size(site.getBox()) : Component.translatable("buildbook.site.corners.text");
            case MOVE, FILE -> isChosen(choice) && project.get().getSite() instanceof Site.Plan plan ? Component.literal(plan.getName()) : Component.translatable("buildbook.site.file.text");
            case PLAN -> Component.translatable("buildbook.site.plan.text");
        };
    }

    private boolean isAdjustable() { return choices.stream().anyMatch(it -> it.kind == Kind.ADJUST); }

    private boolean isMovable() { return choices.stream().anyMatch(it -> it.kind == Kind.MOVE); }

    private static Component size(BlockBox box) {
        return Component.translatable("buildbook.site.size", box.width(), box.height(), box.depth());
    }

    private boolean isChosen(Choice choice) {
        Site site = Progress.siteOf(project.get());
        return switch (choice.kind) {
            case NONE -> site == null;
            case ADJUST, CORNERS -> choice.kind == Kind.ADJUST == isAdjustable() && site instanceof Site.Corners;
            case MOVE, FILE -> choice.kind == Kind.MOVE == isMovable() && site instanceof Site.Plan plan && plan.getDrawing() != null;
            case PLAN -> site instanceof Site.Plan plan && plan.getId().equals(choice.placement.id());
        };
    }

    private void choose(Choice choice) {
        switch (choice.kind) {
            case NONE -> Sites.clear(project.get());
            case ADJUST -> SitePicker.adjust(project.get());
            case CORNERS -> SitePicker.start(project.get());
            case MOVE -> SitePicker.move(project.get());
            case FILE -> files.getPopover().open();
            case PLAN -> {
                if (!isChosen(choice)) Sites.choose(project.get(), choice.placement);
            }
        }
    }

    /** Asks about what stood there before, if there is something. */
    public void ask() {
        before = Sites.countBefore(project.get());
        if (before > 0) question.open();
    }

    @Override
    public void draw(Pen pen, float delta) {
        Area area = getArea();
        Site site = Progress.siteOf(project.get());
        pen.button(area, BookIcon.CORNERS, true);
        if (site != null) pen.icon(BookIcon.CORNERS, area.x() + (area.w() - BookIcon.CORNERS.getWidth()) / 2, area.y() + (area.h() - BookIcon.CORNERS.getHeight()) / 2, pen.getSkin().getYes());
        if (!pen.hovers(area)) return;
        pen.setTooltip(switch (site) {
            case null -> List.of(Component.translatable("buildbook.site.choose"));
            case Site.Corners corners -> List.of(Component.translatable("buildbook.site"), size(corners.getBox()).copy().withStyle(net.minecraft.ChatFormatting.GRAY));
            case Site.Plan plan -> List.of(Component.translatable("buildbook.site"), Component.translatable("buildbook.site.plan", plan.getName()).withStyle(net.minecraft.ChatFormatting.GRAY));
        });
    }

    @Override
    public boolean click(double x, double y, boolean doubleClick) {
        var now = new ArrayList<>(List.of(new Choice(Kind.NONE, null), new Choice(Kind.CORNERS, null)));
        if (SitePicker.canAdjust(project.get())) now.add(1, new Choice(Kind.ADJUST, null));
        if (SitePicker.canMove(project.get())) now.add(new Choice(Kind.MOVE, null));
        now.add(new Choice(Kind.FILE, null));
        Schematics.getPlacements().forEach(it -> now.add(new Choice(Kind.PLAN, it)));
        choices = now;
        sheet.open();
        return true;
    }

    @Override
    public BookOverlay getOverlay() { return question.isShowing() ? question : files.getPopover().isShowing() ? files.getPopover() : sheet; }
}
