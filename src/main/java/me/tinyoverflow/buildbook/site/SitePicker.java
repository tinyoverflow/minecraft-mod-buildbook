package me.tinyoverflow.buildbook.site;

import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.bookbinder.api.selection.Selection;
import me.tinyoverflow.buildbook.Names;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.settings.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Lets the player mark out the building site of a project in the world, and returns to the book. */
public final class SitePicker {
    private SitePicker() {}

    /** Null if there is none in this world. */
    private static BlockBox boxOf(Project project) {
        return project.getSite() instanceof Site.Corners site && site.getPlace().equals(Sites.getPlace()) ? site.getBox() : null;
    }

    /** Whether the site of a project is close enough to change it. */
    public static boolean canAdjust(Project project) {
        BlockBox box = boxOf(project);
        return box != null && Selection.isInReach(box);
    }

    /** From the first corner on. */
    public static void start(Project project) {
        select(project).previous(boxOf(project)).onDone(box -> {
            Sites.choose(project, box);
            show(project, true);
        }).start();
    }

    /** The player pulls at the site that is there already. */
    public static void adjust(Project project) {
        BlockBox old = boxOf(project);
        select(project).box(old).onDone(box -> show(project, !box.equals(old) && Sites.resize(project, box))).start();
    }

    private static Selection select(Project project) {
        return Selection.of(Component.translatable("buildbook.site.pick", Names.of(project)))
            .flying(Config.CAMERA.get())
            .allow(box -> Sites.countSections(box) <= Sites.MAX_SECTIONS)
            .whileTrue(() -> Session.getNotebook() != null && Session.getNotebook().getProjects().contains(project))
            .onCancel(() -> show(project, false));
    }

    private static void show(Project project, boolean asks) {
        Minecraft.getInstance().gui.setScreen(BuildScreen.at(project, asks));
    }
}
