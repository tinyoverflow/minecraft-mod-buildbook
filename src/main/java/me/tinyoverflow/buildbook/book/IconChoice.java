package me.tinyoverflow.buildbook.book;

import java.util.List;
import java.util.function.Supplier;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.Pen;
import me.tinyoverflow.bookbinder.api.widget.BookOverlay;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.ItemPicker;
import me.tinyoverflow.bookbinder.api.widget.Popover;
import me.tinyoverflow.buildbook.ItemIds;
import me.tinyoverflow.buildbook.Names;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.core.Project;
import net.minecraft.network.chat.Component;

final class IconChoice extends BookWidget {
    private final Supplier<Project> project;
    private final Popover popover;

    IconChoice(Supplier<Project> project) {
        super(new Area(0, 0, 18, 18));
        this.project = project;
        var self = new Popover[1];
        var picker = new ItemPicker(() -> ItemIds.find(Names.icon(project.get())), item -> {
            self[0].close();
            project.get().setIcon(ItemIds.of(item));
            Session.changed();
        }).setHint(() -> Component.translatable("buildbook.icon.search"));
        popover = self[0] = new Popover(picker).setPadding(6).setPrepare(picker::clear).setPlace(() -> AddButton.cover(getArea().x(), getArea().y() + 19));
    }

    @Override
    public void draw(Pen pen, float delta) {
        Area area = getArea();
        pen.getGraphics().fakeItem(ItemIds.icon(Names.icon(project.get())), area.x() + 1, area.y() + 1);
        if (!pen.hovers(area)) return;
        pen.getGraphics().fill(area.x(), area.y(), area.x() + area.w(), area.y() + area.h(), pen.getSkin().getHover());
        pen.setTooltip(List.of(Component.translatable("buildbook.icon")));
    }

    @Override
    public boolean click(double x, double y, boolean doubleClick) {
        popover.open();
        return true;
    }

    @Override
    public BookOverlay getOverlay() { return popover; }
}
