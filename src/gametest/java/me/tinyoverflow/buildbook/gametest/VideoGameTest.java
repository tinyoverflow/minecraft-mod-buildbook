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
import me.tinyoverflow.buildbook.core.Box;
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
            view(2, 6.5, 172, -4);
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

    private static final Vec3 HOUSE = new Vec3(.3, FLOOR + 2, -9);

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
        film.look(HOUSE);
        film.walk(3.5, 1.9);
        film.hold(1.6);
        film.look(new Vec3(1.5, FLOOR + 1.6, -8));
        film.arrive();
        film.hold(.5);
        film.say("J", "Write down what you need");
        film.hold(.5);
        press(InputConstants.KEY_J);
        context.waitForScreen(BuildScreen.class);
        film.hold(.6);
        note("oak log", "20", "minecraft:oak_log");
        note("spruce stairs", "72", "minecraft:spruce_stairs");
        film.hold(.6);
        press(InputConstants.KEY_ESCAPE);

        film.say(null, "What you collect counts right away");
        film.hold(.4);
        film.look(new Vec3(5.2, FLOOR + 1.6, 1.6));
        film.hold(.25);
        press(InputConstants.KEY_5);
        film.walk(3.2, 1.7);
        film.aim(new Vec3(5.1, FLOOR + 1.55, 1.6));
        chop(1);
        film.aim(new Vec3(5.1, FLOOR + .6, 1.4));
        chop(0);
        film.look(new Vec3(5.6, FLOOR, 1.4));
        film.walk(4.7, 1.5);
        film.hold(1);
        // It may have jumped too far away
        if (player.get(client -> carriedLogs() < 2)) run("tp @e[type=item] @p");
        film.until(client -> carriedLogs() == 2, 100);
        film.look(HOUSE);
        film.walk(3.4, 1.2);
        film.hold(1);
    }

    private static long carriedLogs() {
        return Progress.of(active(), active().find("minecraft:oak_log").orElseThrow()).carried();
    }

    private void chop(int y) {
        context.getInput().holdKey(options -> options.keyAttack);
        film.until(client -> client.level.getBlockState(new BlockPos(5, FLOOR + y, 1)).isAir(), 100);
        context.getInput().releaseKey(options -> options.keyAttack);
        film.hold(.15);
    }

    private void note(String search, String goal, String item) {
        var add = player.widget(it -> it.note.left, "add");
        point(player.area(add));
        film.click();
        var sheet = player.get(client -> add.getOverlay());
        context.waitFor(client -> sheet.acceptsClick(true));
        // Away from the button, so its tooltip is not in the way
        var area = player.get(client -> sheet.getArea());
        point(new Area(area.x(), area.y() + area.h() * 2 / 3, area.w(), 10));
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
        film.hold(.5);
        film.stay();
        press(InputConstants.KEY_J);
        context.waitForScreen(BuildScreen.class);
        film.hold(.4);
        point(player.get(client -> ((BookbinderScreen) client.gui.screen()).getTabArea(BuildScreen.PROJECTS)));
        film.click();
        var site = player.widget(it -> it.projects.right, "site");
        point(player.area(site));
        film.click();
        var sheet = player.get(client -> site.getOverlay());
        context.waitFor(client -> sheet.acceptsClick(true));
        film.hold(.3);
        // The second and last choice, because there is no schematic yet
        var area = player.get(client -> sheet.getArea());
        point(new Area(area.x(), area.y() + area.h() / 2, area.w(), area.h() / 2));
        film.click();
        context.waitFor(client -> CornerPicker.isFlying());
        // The mod explains the rest itself, at the same place.
        film.say(null, null);
        // First forwards, otherwise it would pass through the own head
        film.look(new Vec3(-2, FLOOR + 1.5, -8));
        film.fly(new Vec3(0, FLOOR + 5, -1.5), 1.7);
        film.hold(1.1);
        film.fly(new Vec3(-7, FLOOR + 5.2, -2), 1.8);
        film.hold(.5);
        // The lower end of the post at the front
        film.look(new Vec3(-3.6, FLOOR + .5, -7));
        film.hold(1.7);
        film.hold(.3);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        film.hold(.35);
        // The upper end of the post on the other side
        film.fly(new Vec3(-7.5, FLOOR + 9, -.5), 1.7);
        film.hold(.25);
        film.look(new Vec3(4.45, FLOOR + 4, -13.45));
        film.hold(2);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        film.land();
        context.waitForScreen(BuildScreen.class);
        var question = player.get(client -> ((BuildScreen) client.gui.screen()).projects.right.find("site", BookWidget.class).orElseThrow().getOverlay());
        context.waitFor(client -> question.acceptsClick(true));
        film.say(null, "What already stands there can count too");
        film.hold(.9);
        point(player.get(client -> Player.tree(question.getChildren()).stream().filter(it -> it.getChildren().isEmpty()).toList().getLast().getArea()));
        film.click();
        context.waitFor(client -> !question.isShowing());
        player.run(client -> check(built("minecraft:oak_log") == 16, "The posts do not count"));
        player.run(client -> check(active().getSite() instanceof Site.Corners chosen && chosen.getBox().equals(Box.between(-4, FLOOR, -8, 4, FLOOR + 3, -14)), "Other corners: " + active().getSite()));
        film.hold(1);
        press(InputConstants.KEY_ESCAPE);
        film.look(new Vec3(.5, FLOOR + 2, -8));
        film.hold(1.2);
    }

    private void schematicScene() {
        film.say(null, "With Litematica, your schematic is the list");
        film.look(new Vec3(1, FLOOR + 3.4, -9));
        film.walk(2.2, .6);
        film.fadeIn();
        film.hold(.9);
        film.look(new Vec3(0, FLOOR + 2.4, -9));
        film.arrive();
        film.hold(.6);

        film.say("J", "Open the book");
        film.hold(.5);
        press(InputConstants.KEY_J);
        context.waitForScreen(BuildScreen.class);
        film.hold(.6);
        point(player.get(client -> ((BookbinderScreen) client.gui.screen()).getTabArea(BuildScreen.PROJECTS)));
        film.click();
        film.say(null, "Choose it as the building site");
        var site = player.widget(it -> it.projects.right, "site");
        point(player.area(site));
        film.click();
        var sheet = player.get(client -> site.getOverlay());
        context.waitFor(client -> sheet.acceptsClick(true));
        film.hold(.3);
        // The third choice, after none and two corners
        var button = player.area(site);
        point(new Area(button.x() - 100, button.y() + 18 + 58, 60, 24));
        film.click();
        player.run(client -> check(active().getSite() instanceof Site.Plan, "No schematic chosen: " + active().getSite()));
        film.say(null, "All materials are now on your list");
        film.hold(.6);
        point(player.get(client -> ((BookbinderScreen) client.gui.screen()).getTabArea(BuildScreen.NOTE)));
        film.click();
        film.hold(.3);
        point(player.entry(it -> it.note.left, "list", 1));
        film.click();
        film.hold(1.2);
        press(InputConstants.KEY_ESCAPE);

        film.say(null, "Every block in the right place counts");
        long before = built("minecraft:glass");
        film.look(new Vec3(3.2, FLOOR + 1.2, -7.5));
        film.walk(3, -4.6);
        film.hold(.5);
        press(InputConstants.KEY_1);
        // Row by row along the wall, always a step ahead of the next block
        place(3.5, FLOOR + 1, -7.45, 3, 1);
        film.walk(2, -4.6);
        place(2.55, FLOOR + 1, -7.4, 2, 1);
        place(4, FLOOR + 2.4, -7.45, 3, 2);
        film.walk(1, -4.7);
        place(3, FLOOR + 2.45, -7.5, 2, 2);
        press(InputConstants.KEY_2);
        place(1.5, FLOOR + 1, -7.45, 1, 1);
        film.walk(.1, -4.6);
        place(-.45, FLOOR + 1, -7.4, -1, 1);
        press(InputConstants.KEY_3);
        place(.4, FLOOR, -7.45, 0, 0);
        press(InputConstants.KEY_2);
        film.walk(-.5, -4.6);
        place(2, FLOOR + 2.45, -7.5, 1, 2);
        place(1, FLOOR + 2.5, -7.55, 0, 2);
        film.look(new Vec3(1.5, FLOOR + 2, -8));
        film.walk(-.3, -3.4);
        film.hold(.9);
        player.run(client -> check(Progress.of(active(), active().find("minecraft:glass").orElseThrow()).built() == before + 4, "The glass is not there"));

        film.say("H", "See which chests have the rest");
        film.hold(.4);
        film.stay();
        press(InputConstants.KEY_H);
        film.hold(.35);
        var chest = new Vec3(-3.4, FLOOR + .6, -4.4);
        film.look(chest);
        film.hold(1.1);
        film.walk(-2.5, -2.7);
        film.arrive();
        film.aim(chest);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        film.until(client -> client.gui.screen() instanceof AbstractContainerScreen<?>, 40);
        film.hold(.5);
        // The third slot of a chest with three rows
        double scale = player.get(client -> (double) client.getWindow().getGuiScale());
        int[] size = player.get(client -> new int[] {client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight()});
        film.point(((size[0] - 176) / 2 + 8 + 2 * 18 + 8) * scale, ((size[1] - 168) / 2 + 18 + 8) * scale);
        film.hold(.5);
        film.click();
        // Into the inventory
        film.point(((size[0] - 176) / 2 + 8 + 2 * 18 + 8) * scale, ((size[1] - 168) / 2 + 85 + 8) * scale);
        film.click();
        film.hold(.5);
        press(InputConstants.KEY_ESCAPE);
        film.look(new Vec3(.5, FLOOR + 2.2, -8));
        film.walk(-1.2, -2.2);
        film.hold(1.1);
        film.cut(() -> {
            house();
            run("item replace entity @p hotbar.1 with air");
            view(5.5, 3.5, 150, -6);
            quiet();
        });
        film.say(null, "Buildbook: only you need it, on any server");
        film.look(new Vec3(.5, FLOOR + 3, -9));
        film.walk(3.2, 1.2);
        film.fadeIn();
        film.hold(1.6);
        film.look(new Vec3(-.5, FLOOR + 3.4, -9));
        film.hold(2.4);
    }

    private long built(String item) {
        return player.get(client -> Progress.of(active(), active().find(item).orElseThrow()).built());
    }

    private void press(int key) {
        context.getInput().pressKey(key);
        context.waitTicks(2);
    }

    /** Looks at a side of another block, so that the new one gets to its place in the front wall. */
    private void place(double x, double y, double z, int blockX, int blockY) {
        film.aim(new Vec3(x, y, z));
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        film.hold(.1);
        player.run(client -> check(!client.level.getBlockState(new BlockPos(blockX, FLOOR + blockY, -8)).isAir(), "Nothing placed at " + blockX + " " + blockY + ", but looking at " + client.hitResult.getLocation() + " from " + client.player.position()));
    }

    private void point(Area area) {
        double[] at = player.get(client -> {
            var book = (BookbinderScreen) client.gui.screen();
            double scale = client.getWindow().getGuiScale();
            return new double[] {book.screenX(area.getCenterX()) * scale, book.screenY(area.getCenterY()) * scale};
        });
        film.point(at[0], at[1]);
    }
}
