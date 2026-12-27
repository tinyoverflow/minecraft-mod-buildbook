package me.tinyoverflow.buildbook.book;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookColor;
import me.tinyoverflow.bookbinder.api.Pen;
import me.tinyoverflow.bookbinder.api.TextLayout;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.Length;
import me.tinyoverflow.buildbook.Numbers;
import me.tinyoverflow.buildbook.Progress;
import me.tinyoverflow.buildbook.compat.Stock;
import me.tinyoverflow.buildbook.core.Amounts;
import me.tinyoverflow.buildbook.core.Project;
import net.minecraft.network.chat.Component;

/** Two columns with a colored square, a word and an amount. */
final class Legend extends BookWidget {
    /** @param color null for an empty square */
    private record Part(String name, long amount, BookColor color, int wrong) {}

    private final Supplier<Object> of;

    Legend(Supplier<Object> of) {
        super(new Area(0, 0, 120, 24));
        this.of = of;
        setWidth(Length.FILL);
    }

    private List<Part> parts() {
        Object shown = of.get();
        Project project = shown instanceof MaterialEntry entry ? entry.project() : (Project) shown;
        if (project == null) return List.of();
        Amounts amounts = shown instanceof MaterialEntry entry ? entry.amounts() : Progress.of(project);
        int wrong = shown instanceof MaterialEntry entry ? entry.wrong() : Progress.wrong(project);
        var parts = new ArrayList<Part>();
        boolean site = Progress.siteOf(project) != null;
        if (site || amounts.ticked() > 0) parts.add(new Part(site ? "built" : "checked", amounts.built() + amounts.ticked(), Rows.BUILT, wrong));
        parts.add(new Part("carried", amounts.carried(), Rows.CARRIED, 0));
        if (Stock.isAvailable()) parts.add(new Part("stored", amounts.stored(), Rows.STORED, 0));
        parts.add(new Part("missing", amounts.missing(), null, 0));
        return parts;
    }

    @Override
    public int getContentHeight(int width) {
        return Math.max(1, Math.ceilDiv(parts().size(), 2)) * 12;
    }

    @Override
    public void draw(Pen pen, float delta) {
        var parts = parts();
        var g = pen.getGraphics();
        var colors = pen.getColors();
        int step = (getArea().w() + 8) / 2;
        for (int i = 0; i < parts.size(); i++) {
            Part part = parts.get(i);
            Area cell = new Area(getArea().x() + i % 2 * step, getArea().y() + i / 2 * 12, step - 8, 12);
            int y = cell.y() + 1;
            g.fill(cell.x(), y, cell.x() + 7, y + 7, pen.getSkin().getOutline());
            // The empty part of a bar is dark too.
            if (part.color != null) g.fill(cell.x() + 1, y + 1, cell.x() + 6, y + 6, pen.getSkin().getColor(part.color));
            String amount = Numbers.format(part.amount);
            boolean wrong = part.wrong > 0;
            int color = wrong ? pen.getSkin().getNo() : part.color == null && part.amount == 0 ? colors.muted() : colors.text();
            pen.textRight(amount, cell.x() + cell.w(), y, color, colors.shadow());
            String name = Component.translatable("buildbook." + part.name).getString();
            int room = cell.w() - 11 - pen.measure(amount) - 4;
            pen.text(TextLayout.fit(wrong ? name + " !" : name, room, pen::measure), cell.x() + 11, y, wrong ? color : colors.muted(), colors.shadow());
            if (wrong && pen.hovers(cell)) pen.setTooltip(List.of(Component.translatable("buildbook.wrong.tooltip", Numbers.format(part.wrong))));
        }
    }
}
