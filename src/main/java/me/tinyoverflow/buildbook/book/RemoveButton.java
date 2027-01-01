package me.tinyoverflow.buildbook.book;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookIcon;
import me.tinyoverflow.bookbinder.api.Pen;
import me.tinyoverflow.bookbinder.api.widget.BookOverlay;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.ConfirmButton;
import me.tinyoverflow.bookbinder.api.widget.IconButton;
import me.tinyoverflow.bookbinder.api.widget.Popover;
import net.minecraft.network.chat.Component;

final class RemoveButton extends BookWidget {
    /** In a list. */
    static final int SMALL = 9;
    private static final int ROW_WIDTH = 176;
    private static final int ROW_HEIGHT = 28;

    private final Supplier<Component> tooltip;
    private final BooleanSupplier enabled;
    private final boolean small;
    private final Popover question;

    RemoveButton(Supplier<Component> tooltip, Supplier<Component> question, Supplier<Component> explanation, Supplier<Component> confirm, Runnable click, BooleanSupplier enabled, boolean small) {
        super(new Area(0, 0, small ? SMALL : IconButton.SIZE, small ? SMALL : IconButton.SIZE));
        this.tooltip = tooltip;
        this.enabled = enabled;
        this.small = small;
        this.question = ConfirmButton.question(question, explanation, confirm, click);
    }

    /** The entry of a list with such a button in its upper right corner. */
    static Area entry(Area button) { return new Area(button.x() + button.w() - ROW_WIDTH, button.y() - 2, ROW_WIDTH + 4, ROW_HEIGHT); }

    @Override
    public void draw(Pen pen, float delta) {
        Area area = getArea();
        boolean hovered = pen.hovers(area);
        if (small) {
            // In a list, only the entry below the mouse has one.
            if (!pen.hovers(entry(area))) return;
            pen.icon(BookIcon.CROSS, area.x() + 1, area.y() + 2, hovered ? pen.getSkin().getNo() : pen.getColors().muted());
        } else {
            pen.button(area, BookIcon.DELETE, enabled.getAsBoolean());
            if (enabled.getAsBoolean()) pen.icon(BookIcon.DELETE, area.x() + (area.w() - BookIcon.DELETE.getWidth()) / 2, area.y() + (area.h() - BookIcon.DELETE.getHeight()) / 2, pen.getSkin().getNo());
        }
        if (hovered) pen.setTooltip(List.of(tooltip.get()));
    }

    @Override
    public boolean click(double x, double y, boolean doubleClick) {
        if (!enabled.getAsBoolean()) return false;
        question.open();
        return true;
    }

    @Override
    public BookOverlay getOverlay() { return question; }
}
