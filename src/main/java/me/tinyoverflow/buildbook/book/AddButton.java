package me.tinyoverflow.buildbook.book;

import java.util.function.Consumer;
import java.util.function.Supplier;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookIcon;
import me.tinyoverflow.bookbinder.api.BookbinderScreen;
import me.tinyoverflow.bookbinder.api.Pen;
import me.tinyoverflow.bookbinder.api.widget.BookOverlay;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.IconButton;
import me.tinyoverflow.bookbinder.api.widget.ItemPicker;
import me.tinyoverflow.bookbinder.api.widget.Length;
import me.tinyoverflow.bookbinder.api.widget.Popover;
import me.tinyoverflow.buildbook.ItemIds;
import me.tinyoverflow.buildbook.core.Project;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Covers the list below it with all items. */
final class AddButton extends BookWidget {
    private static final int WIDTH = 176;
    /** Space below the pages. */
    private static final int BOTTOM = 16;

    private final Popover popover;

    AddButton(Supplier<Project> project, Consumer<Item> added) {
        super(new Area(0, 0, IconButton.SIZE, IconButton.SIZE));
        var self = new Popover[1];
        var picker = new ItemPicker(() -> Items.AIR, item -> {
            self[0].close();
            added.accept(item);
        }).setHint(() -> Component.translatable("buildbook.add")).setChosen(item -> project.get().find(ItemIds.of(item)).isPresent());
        picker.setHeight(Length.FILL);
        popover = self[0] = new Popover(picker).setPadding(6).setPrepare(picker::clear).setPlace(() -> cover(getArea().x() + getArea().w() - WIDTH, getArea().y() - 2));
    }

    /** From there down to the end of the page. */
    static Area cover(int x, int y) {
        return new Area(x, y, WIDTH, Math.min(278, BookbinderScreen.getBookHeight() - BOTTOM - y));
    }

    @Override
    public void draw(Pen pen, float delta) {
        pen.button(getArea(), BookIcon.PLUS, true);
        if (pen.hovers(getArea())) pen.setTooltip(java.util.List.of(Component.translatable("buildbook.add")));
    }

    @Override
    public boolean click(double x, double y, boolean doubleClick) {
        popover.open();
        return true;
    }

    @Override
    public BookOverlay getOverlay() { return popover; }
}
