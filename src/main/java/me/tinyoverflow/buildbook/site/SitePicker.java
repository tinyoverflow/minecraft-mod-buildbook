package me.tinyoverflow.buildbook.site;

import me.tinyoverflow.bookbinder.api.BookToast;
import me.tinyoverflow.bookbinder.api.Toasts;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.bookbinder.api.selection.Placement;
import me.tinyoverflow.bookbinder.api.selection.Selection;
import me.tinyoverflow.buildbook.Buildbook;
import me.tinyoverflow.buildbook.Names;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.preview.Preview;
import me.tinyoverflow.buildbook.schematic.Schematic;
import me.tinyoverflow.buildbook.schematic.SchematicFiles;
import me.tinyoverflow.buildbook.settings.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

/** Lets the player mark out the building site of a project in the world, and returns to the book. */
public final class SitePicker {
    /** Blocks between the player and a schematic. */
    private static final int DISTANCE = 5;
    private static final int FURTHEST = 48;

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

    private static Site.Plan planOf(Project project) {
        return project.getSite() instanceof Site.Plan plan && plan.getDrawing() != null && plan.getPlace().equals(Sites.getPlace()) ? plan : null;
    }

    /** Whether the project has a schematic from a file, and it is close enough to move it. */
    public static boolean canMove(Project project) {
        var plan = planOf(project);
        return plan != null && Sites.getSchematic(plan) != null && Selection.isInReach(plan.getDrawing().placement().box());
    }

    /** The player moves, turns or cuts the schematic that is there already. */
    public static void move(Project project) {
        var plan = planOf(project);
        place(project, plan.getDrawing().file(), Sites.getSchematic(plan), plan.getDrawing().placement());
    }

    /** Lets the player place a schematic for a new project. Without a place, the project is gone again. */
    public static void placeNew(String file, Schematic schematic) {
        var client = Minecraft.getInstance();
        if (client.player == null || Session.getNotebook() == null) return;
        var project = Session.getNotebook().create();
        project.setName(SchematicFiles.nameOf(file));
        place(project, file, schematic, inFrontOf(client.player, schematic), () -> {
            Session.getNotebook().remove(project);
            Session.changed();
            client.gui.setScreen(BuildScreen.atSchematics());
        });
    }

    /** Reads a file, and lets the player place it. */
    public static void place(Project project, String file) {
        var client = Minecraft.getInstance();
        var level = client.level;
        SchematicFiles.read(file).whenCompleteAsync((schematic, error) -> {
            // The player did something else in the meantime.
            if (client.level != level || client.player == null || Selection.getActive() != null || Session.getNotebook() == null || !Session.getNotebook().getProjects().contains(project)) return;
            if (error == null) {
                place(project, file, schematic, inFrontOf(client.player, schematic));
                return;
            }
            Buildbook.LOGGER.error("The schematic could not be read", error);
            Toasts.show(BookToast.of(Buildbook.ID, Component.translatable("buildbook.schematics.broken")).text(Component.literal(SchematicFiles.nameOf(file))).id("schematic"));
        }, client);
    }

    /** On the ground they stand on, and far enough away to see it. */
    private static Placement inFrontOf(Player player, Schematic schematic) {
        double distance = Math.min(DISTANCE + Math.max(schematic.getWidth(), schematic.getDepth()) / 2.0, FURTHEST);
        double angle = Math.toRadians(player.getYRot());
        int x = (int) Math.floor(player.getX() - Math.sin(angle) * distance - schematic.getWidth() / 2.0 + .5);
        int z = (int) Math.floor(player.getZ() + Math.cos(angle) * distance - schematic.getDepth() / 2.0 + .5);
        int y = Math.clamp(player.getBlockY(), player.level().getMinY(), Math.max(player.level().getMinY(), player.level().getMaxY() - schematic.getHeight() + 1));
        return Placement.of(new BlockBox(x, y, z, x + schematic.getWidth() - 1, y + schematic.getHeight() - 1, z + schematic.getDepth() - 1));
    }

    private static void place(Project project, String file, Schematic schematic, Placement start) { place(project, file, schematic, start, () -> show(project, false)); }

    private static void place(Project project, String file, Schematic schematic, Placement start, Runnable cancel) {
        var before = project.getSite();
        var selection = select(project).allow(box -> true).onCancel(cancel).placing(start).onChange(Preview::move).onPlaced(placement -> {
            var drawing = new Site.Drawing(file, placement);
            if (!(before instanceof Site.Plan plan && plan == project.getSite() && drawing.equals(plan.getDrawing()))) Sites.choose(project, drawing);
            show(project, false);
        });
        selection.start();
        Preview.place(selection, schematic, start, before instanceof Site.Plan plan ? plan.getId() : null);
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
