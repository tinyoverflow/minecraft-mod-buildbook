package me.tinyoverflow.buildbook.gametest;

import static me.tinyoverflow.buildbook.gametest.Player.active;
import static me.tinyoverflow.buildbook.gametest.Player.check;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.util.List;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookbinderScreen;
import me.tinyoverflow.bookbinder.api.Design;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.buildbook.Progress;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.gametest.film.Film;
import me.tinyoverflow.buildbook.site.CornerPicker;
import me.tinyoverflow.buildbook.site.Sites;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Plays the tutorial and records it to the file in VIDEO. Needs Litematica and Stashbook. */
public final class VideoGameTest extends GalleryGameTest {
    private Film film;

    @Override
    public void runTest(ClientGameTestContext context) {
        String file = System.getenv("VIDEO");
        if (file == null) return;
        this.context = context;
        player = new Player(context);
        film = new Film(context);
        int height = Integer.parseInt(System.getenv().getOrDefault("VIDEO_HEIGHT", "1080"));
        try (var world = context.worldBuilder().create()) {
            game = world;
            player.window(height * 16 / 9, height, height / 360);
            for (String command : List.of("gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule show_advancement_messages false", "recipe give @a *", "time set 2500")) run(command);
            meadow();
            player.run(client -> {
                me.tinyoverflow.bookbinder.internal.Config.get().setDesign(Design.LIGHT);
                active().setName("Lake house");
                active().setIcon("minecraft:oak_door");
                Session.changed();
            });
            player.run(client -> fi.dy.masa.litematica.config.Configs.InfoOverlays.BLOCK_INFO_LINES_ENABLED.setBooleanValue(false));
            player.run(client -> {
                fi.dy.masa.litematica.compat.iris.IrisRenderingFix.INSTANCE.wasWarned = true;
                fi.dy.masa.litematica.config.Configs.Colors.SCHEMATIC_OVERLAY_COLOR_MISSING.setValueFromString("#1833B3E6");
                fi.dy.masa.litematica.config.Configs.Visuals.RENDER_BLOCKS_AS_TRANSLUCENT.setBooleanValue(true);
                fi.dy.masa.litematica.config.Configs.Visuals.GHOST_BLOCK_ALPHA.setDoubleValue(.55);
            });
            foundation();
            fill(5, 0, -9, 5, 2, -8, "air");
            // A bit of a tree, beside the player
            fill(5, 0, 1, 5, 1, 1, "oak_log");
            run("gamemode survival @a");
            storage();
            run("item replace entity @p hotbar.4 with minecraft:iron_axe");
            context.waitTicks(200);
            Shaders.use(context);
            quiet();
            view(3.5, 1.5, 158, -4);
            if (System.getenv("VIDEO_THUMBNAIL") != null) {
                thumbnail(Path.of(file));
                return;
            }
            film.start(Path.of(file));
            try {
                byHand();
                corners();
                film.cut(this::prepareSchematic);
                schematicScene();
                film.fadeOut(1.2);
                film.stop();
            } catch (Throwable error) {
                Film.abort();
                throw error;
            }
        }
    }

    private void schematic() {
        house();
        player.run(client -> LitematicaGameTest.Placements.place(client.level, new BlockPos(-5, FLOOR, -15), new BlockPos(5, FLOOR + 7, -7), "Lake house"));
        fill(-5, 0, -15, 5, 8, -7, "air");
        foundation();
        fill(5, 0, -9, 5, 2, -8, "air");
        fill(-3, 1, -8, 3, 3, -8, "air");
        fill(0, 0, -8, 0, 0, -8, "air");
    }

    private void prepareSchematic() {
        player.run(client -> {
            Sites.clear(active());
            for (var material : active().getMaterials()) active().remove(material);
            Session.changed();
        });
        run("clear @a");
        schematic();
        String[] items = {"glass 8", "oak_planks 20", "oak_door 1", "spruce_stairs 16", "iron_axe 1"};
        for (int i = 0; i < items.length; i++) run("item replace entity @p hotbar." + i + " with minecraft:" + items[i]);
        view(3.5, 1.5, 158, -4);
        context.waitTicks(100);
        quiet();
    }

    /** Some views of a house that is only finished on the left, one second each. The last one is for the note. */
    private void thumbnail(Path file) {
        prepareSchematic();
        run("clear @a");
        house();
        fill(1, 0, -15, 5, 8, -7, "air");
        walls(0, 0, "stone_bricks");
        fill(-4, 0, -14, -4, 0, -14, "oak_log");
        fill(-4, 0, -8, -4, 0, -8, "oak_log");
        for (int z : new int[] {-14, -8}) fill(4, 0, z, 4, 0, z, "air");
        fill(0, 0, -8, 0, 1, -8, "air");
        run("kill @e[type=item]");
        player.run(client -> {
            fi.dy.masa.litematica.config.Configs.Visuals.ENABLE_PLACEMENT_BOXES_RENDERING.setBooleanValue(false);
            fi.dy.masa.litematica.config.Configs.Colors.SCHEMATIC_OVERLAY_COLOR_MISSING.setValueFromString("#5033B3E6");
            Sites.choose(active(), me.tinyoverflow.buildbook.compat.Schematics.getPlacements().getFirst());
            client.gui.hud.toggle();
        });
        run("gamemode spectator @a");
        context.waitTicks(60);
        quiet();
        film.start(file);
        double[][] views = {{-1.5, 0, 1, 186, -12}, {-3, .5, 1, 200, -14}, {2, .5, 2, 165, -14}, {5, 1, 1, 150, -14}, {-2, 3, 3, 188, 2}, {4, 4, 3, 155, 6}};
        for (double[] view : views) {
            run("tp @a " + view[0] + " " + (FLOOR + view[1]) + " " + view[2] + " " + view[3] + " " + view[4]);
            film.hold(1);
        }
        player.run(client -> client.gui.hud.toggle());
        film.hold(1);
        film.stop();
    }

    private void byHand() {
        film.say(null, "Buildbook: the shopping list for your next build");
        film.look(171, -7, 3);
        film.say("J", "Write down what you need");
        film.hold(.6);
        press(InputConstants.KEY_J);
        context.waitForScreen(BuildScreen.class);
        film.hold(.6);
        note("oak log", "20", "minecraft:oak_log");
        note("spruce stairs", "72", "minecraft:spruce_stairs");
        film.hold(.6);
        press(InputConstants.KEY_ESCAPE);

        film.say(null, "What you collect counts right away");
        film.hold(.5);
        press(InputConstants.KEY_5);
        for (double y : new double[] {1.5, .5}) {
            film.look(new Vec3(5.1, FLOOR + y, 1.5), .7);
            context.getInput().holdKey(options -> options.keyAttack);
            context.waitFor(client -> client.level.getBlockState(new BlockPos(5, FLOOR + (int) y, 1)).isAir(), 100);
            context.getInput().releaseKey(options -> options.keyAttack);
            film.hold(.3);
        }
        context.getInput().holdKeyFor(options -> options.keyUp, 6);
        // It may have jumped too far away
        run("tp @e[type=item] @p");
        context.waitFor(client -> Progress.of(active(), active().find("minecraft:oak_log").orElseThrow()).carried() == 2, 100);
        context.getInput().holdKeyFor(options -> options.keyDown, 6);
        film.hold(.8);
    }

    private void note(String search, String goal, String item) {
        var add = player.widget(it -> it.note.left, "add");
        point(player.area(add), .6);
        film.click();
        var sheet = player.get(client -> add.getOverlay());
        context.waitFor(client -> sheet.acceptsClick(true));
        // Away from the button, so its tooltip is not in the way
        var area = player.get(client -> sheet.getArea());
        point(new Area(area.x(), area.y() + area.h() * 2 / 3, area.w(), 10), .5);
        film.type(search);
        film.hold(.5);
        press(InputConstants.KEY_RETURN);
        context.waitFor(client -> !sheet.isShowing());
        film.hold(.4);
        film.type(goal);
        film.hold(.3);
        press(InputConstants.KEY_RETURN);
        player.run(client -> check(active().find(item).orElseThrow().getGoal() == Integer.parseInt(goal), "Wrong goal for " + item));
        film.hold(.4);
    }

    private void corners() {
        film.say("J", "Mark your building site from above");
        film.look(171, -7, .8);
        press(InputConstants.KEY_J);
        context.waitForScreen(BuildScreen.class);
        film.hold(.4);
        point(player.get(client -> ((BookbinderScreen) client.gui.screen()).getTabArea(BuildScreen.PROJECTS)), .7);
        film.click();
        var site = player.widget(it -> it.projects.right, "site");
        point(player.area(site), .7);
        film.click();
        var sheet = player.get(client -> site.getOverlay());
        context.waitFor(client -> sheet.acceptsClick(true));
        film.hold(.3);
        // The second and last choice, because there is no schematic yet
        var area = player.get(client -> sheet.getArea());
        point(new Area(area.x(), area.y() + area.h() / 2, area.w(), area.h() / 2), .6);
        film.click();
        context.waitFor(client -> CornerPicker.isFlying());
        // The mod explains the rest itself, at the same place.
        film.say(null, null);
        film.hold(.3);
        var above = new Vec3(-9.5, FLOOR + 9.5, -1);
        // First forwards, otherwise it would pass through the own head
        film.fly(new Vec3(1, FLOOR + 5, -1), new Vec3(-1, FLOOR + 1, -8), 1.3);
        film.fly(above, new Vec3(-4.5, FLOOR, -6.5), 2.2);
        film.hold(.3);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        film.hold(.4);
        film.fly(above, new Vec3(4.5, FLOOR + 4, -13.5), 1.8);
        film.hold(.4);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitForScreen(BuildScreen.class);
        var question = player.get(client -> ((BuildScreen) client.gui.screen()).projects.right.find("site", BookWidget.class).orElseThrow().getOverlay());
        context.waitFor(client -> question.acceptsClick(true));
        film.say(null, "What already stands there can count too");
        film.hold(.9);
        point(player.get(client -> Player.tree(question.getChildren()).stream().filter(it -> it.getChildren().isEmpty()).toList().getLast().getArea()), .7);
        film.click();
        context.waitFor(client -> !question.isShowing());
        player.run(client -> check(built("minecraft:oak_log") == 16, "The posts do not count"));
        film.hold(1);
        press(InputConstants.KEY_ESCAPE);
        film.hold(1.2);
    }

    private void schematicScene() {
        film.say(null, "With Litematica, your schematic is the list");
        film.look(171, -7, 2.6);

        film.say("J", "Open the book");
        film.hold(.5);
        press(InputConstants.KEY_J);
        context.waitForScreen(BuildScreen.class);
        film.hold(.6);
        point(player.get(client -> ((BookbinderScreen) client.gui.screen()).getTabArea(BuildScreen.PROJECTS)), .7);
        film.click();
        film.say(null, "Choose it as the building site");
        var site = player.widget(it -> it.projects.right, "site");
        point(player.area(site), .7);
        film.click();
        var sheet = player.get(client -> site.getOverlay());
        context.waitFor(client -> sheet.acceptsClick(true));
        film.hold(.3);
        // The third choice, after none and two corners
        var button = player.area(site);
        point(new Area(button.x() - 100, button.y() + 18 + 58, 60, 24), .6);
        film.click();
        player.run(client -> check(active().getSite() instanceof Site.Plan, "No schematic chosen: " + active().getSite()));
        film.say(null, "All materials are now on your list");
        film.hold(.6);
        point(player.get(client -> ((BookbinderScreen) client.gui.screen()).getTabArea(BuildScreen.NOTE)), .7);
        film.click();
        film.hold(.3);
        point(player.entry(it -> it.note.left, "list", 1), .5);
        film.click();
        film.hold(1.2);
        press(InputConstants.KEY_ESCAPE);

        film.say(null, "Every block in the right place counts");
        context.getInput().holdKey(options -> options.keyUp);
        film.look(182, 14, 1.35);
        context.getInput().releaseKey(options -> options.keyUp);
        film.hold(.2);
        long before = built("minecraft:glass");
        press(InputConstants.KEY_1);
        place(3.5, 1, .55);
        place(2.5, 1, .4);
        press(InputConstants.KEY_3);
        place(.4, 0, .55);
        press(InputConstants.KEY_2);
        place(1.5, 1, .5);
        film.hold(.6);
        player.run(client -> check(Progress.of(active(), active().find("minecraft:glass").orElseThrow()).built() == before + 2, "The glass is not there"));

        film.say("H", "See which chests have the rest");
        film.look(118, 12, .9);
        press(InputConstants.KEY_H);
        film.hold(1.2);
        film.look(new Vec3(-3.5, FLOOR + .7, -4.5), .5);
        context.getInput().holdKey(options -> options.keyUp);
        context.waitFor(client -> client.player.getX() < -.6, 100);
        context.getInput().releaseKey(options -> options.keyUp);
        film.look(new Vec3(-3.5, FLOOR + .7, -4.5), .3);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitFor(client -> client.gui.screen() instanceof AbstractContainerScreen<?>);
        film.hold(.5);
        // The third slot of a chest with three rows
        double scale = player.get(client -> (double) client.getWindow().getGuiScale());
        int[] size = player.get(client -> new int[] {client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight()});
        film.point(((size[0] - 176) / 2 + 8 + 2 * 18 + 8) * scale, ((size[1] - 168) / 2 + 18 + 8) * scale, .7);
        film.hold(.5);
        film.click();
        // Into the inventory
        film.point(((size[0] - 176) / 2 + 8 + 2 * 18 + 8) * scale, ((size[1] - 168) / 2 + 85 + 8) * scale, .6);
        film.click();
        film.hold(.5);
        press(InputConstants.KEY_ESCAPE);
        film.hold(1);
        film.cut(() -> {
            house();
            run("item replace entity @p hotbar.1 with air");
            view(5.5, 2.5, 150, -6);
            quiet();
        });
        film.say(null, "Buildbook: only you need it, on any server");
        film.look(166, -8, 4.5);
    }

    private long built(String item) {
        return player.get(client -> Progress.of(active(), active().find(item).orElseThrow()).built());
    }

    private void press(int key) {
        context.getInput().pressKey(key);
        context.waitTicks(2);
    }

    /** On the block below, in the front wall. */
    private void place(double x, int y, double seconds) {
        film.look(new Vec3(x, FLOOR + y, -7.45), seconds);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        film.hold(.15);
    }

    private void point(Area area, double seconds) {
        double[] at = player.get(client -> {
            var book = (BookbinderScreen) client.gui.screen();
            double scale = client.getWindow().getGuiScale();
            return new double[] {book.screenX(area.getCenterX()) * scale, book.screenY(area.getCenterY()) * scale};
        });
        film.point(at[0], at[1], seconds);
    }
}
