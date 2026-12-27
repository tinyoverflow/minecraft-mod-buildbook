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
import me.tinyoverflow.buildbook.Numbers;
import net.minecraft.network.chat.Component;

final class MaterialRow extends BookWidget {
    private final MaterialEntry entry;
    private final Supplier<Component> query;
    private final SegmentedBar bar = new SegmentedBar();

    MaterialRow(MaterialEntry entry, Supplier<Component> query) {
        super(new Area(0, 0, 120, 24));
        this.entry = entry;
        this.query = query;
        setWidth(Length.FILL);
        setHeight(Length.FILL);
    }

    @Override
    public void draw(Pen pen, float delta) {
        Area area = getArea();
        var colors = pen.getColors();
        var amounts = entry.amounts();
        int wrong = entry.wrong();
        boolean done = amounts.isDone();
        int x = area.x() + 25;
        int right = area.x() + area.w() - 5;
        pen.getGraphics().fakeItem(entry.getIcon(), area.x() + 4, area.y() + 4);
        String name = TextLayout.fit(entry.name(), right - x - 12, pen::measure);
        pen.marked(name, x, area.y() + 4, done ? colors.muted() : colors.text(), colors.shadow(), SearchQuery.of(query.get().getString()));
        int red = pen.getSkin().getNo();
        if (done) {
            if (wrong > 0) pen.text("!", right - 5, area.y() + 5, red, colors.shadow());
            else pen.icon(BookIcon.CHECK, right - BookIcon.CHECK.getWidth(), area.y() + 5, pen.getSkin().getYes());
            Component line = wrong > 0 ? Component.translatable("buildbook.wrong", Numbers.format(wrong))
                : amounts.ticked() > 0 ? Component.translatable("buildbook.ticked") : Component.translatable("buildbook.complete", Numbers.format(amounts.goal()));
            pen.text(TextLayout.fit(line.getString(), right - x, pen::measure), x, area.y() + 14, wrong > 0 ? red : colors.muted(), colors.shadow());
            return;
        }
        if (wrong > 0) pen.text("!", x + pen.measure(name) + 3, area.y() + 4, red, colors.shadow());
        String amount = Numbers.format(amounts.goal() - amounts.missing()) + " / " + Numbers.format(amounts.goal());
        pen.textRight(amount, right, area.y() + 14, colors.heading(), colors.shadow());
        bar.setSegments(Rows.segments(amounts));
        bar.draw(pen.getGraphics(), x, area.y() + 16, Math.max(12, Math.min(area.w() - 90, right - pen.measure(amount) - 6 - x)), 5);
    }
}
