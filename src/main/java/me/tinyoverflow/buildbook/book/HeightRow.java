package me.tinyoverflow.buildbook.book;

import java.util.function.Supplier;
import me.tinyoverflow.bookbinder.api.widget.NumberRange;
import me.tinyoverflow.bookbinder.api.widget.SliderRow;
import me.tinyoverflow.buildbook.Numbers;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.settings.Config;
import net.minecraft.network.chat.Component;

/** Up to which layer the schematic of a project can be seen in the world. At the end it is all of it. */
final class HeightRow {
    private HeightRow() {}

    static SliderRow of(Supplier<Project> project) {
        var row = new SliderRow(Component.translatable("buildbook.height"), () -> new NumberRange(1, highest(project.get()), 1), value -> name(value, highest(project.get())),
            () -> project.get().getSite() instanceof Site.Plan plan ? Math.min(plan.getHeight(), highest(project.get())) : 1, value -> set(project.get(), value)).setWheel();
        row.setVisible(() -> Config.GHOST.get() && Config.GHOST_HEIGHT.get() && !project.get().isArchived() && highest(project.get()) > 1);
        return row;
    }

    private static Component name(int value, int highest) {
        return value >= highest ? Component.translatable("buildbook.height.all") : Component.translatable("buildbook.height.some", Numbers.format(value), Numbers.format(highest));
    }

    private static void set(Project project, int value) {
        if (!(project.getSite() instanceof Site.Plan plan)) return;
        plan.setHeight(value >= highest(project) ? Site.Plan.ALL : value);
        Session.changed();
    }

    /** What was cut off does not count. 1 if there is nothing to choose. */
    private static int highest(Project project) {
        return project.getSite() instanceof Site.Plan plan && plan.getDrawing() != null ? plan.getDrawing().placement().box().height() : 1;
    }
}
