package me.tinyoverflow.buildbook.book;

import java.util.List;
import java.util.function.BooleanSupplier;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookIcon;
import me.tinyoverflow.bookbinder.api.Pen;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import net.minecraft.network.chat.Component;

/** Takes a material of a schematic out of the list, or brings it back. It can always be undone, so there is no question. */
final class ExcludeButton extends BookWidget {
    private final BooleanSupplier excluded;
    private final Runnable click;

    ExcludeButton(BooleanSupplier excluded, Runnable click) {
        super(new Area(0, 0, RemoveButton.SMALL, RemoveButton.SMALL));
        this.excluded = excluded;
        this.click = click;
    }

    @Override
    public void draw(Pen pen, float delta) {
        Area area = getArea();
        boolean back = excluded.getAsBoolean();
        // The way back is always there, so that the player finds it.
        if (!back && !pen.hovers(RemoveButton.entry(area))) return;
        boolean hovered = pen.hovers(area);
        var colors = pen.getSkin();
        pen.icon(back ? BookIcon.PLUS : BookIcon.CROSS, area.x() + 1, area.y() + 2, !hovered ? pen.getColors().muted() : back ? colors.getYes() : colors.getNo());
        if (hovered) pen.setTooltip(List.of(Component.translatable(back ? "buildbook.include" : "buildbook.exclude")));
    }

    @Override
    public boolean click(double x, double y, boolean doubleClick) {
        click.run();
        return true;
    }
}
