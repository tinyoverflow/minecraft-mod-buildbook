package me.tinyoverflow.buildbook.gametest;

import static me.tinyoverflow.buildbook.gametest.Player.active;
import static me.tinyoverflow.buildbook.gametest.Player.check;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.util.List;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookbinderScreen;
import me.tinyoverflow.bookbinder.api.Design;
import me.tinyoverflow.buildbook.Progress;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.gametest.film.Film;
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
            // Shaders make the blue so strong that the blocks behind it disappear.
            player.run(client -> fi.dy.masa.litematica.config.Configs.Colors.SCHEMATIC_OVERLAY_COLOR_MISSING.setValueFromString("#0833B3E6"));
            schematic();
            run("gamemode survival @a");
            storage();
            String[] items = {"glass 8", "oak_planks 20", "oak_door 1", "spruce_stairs 16", "iron_axe 1"};
            for (int i = 0; i < items.length; i++) run("item replace entity @p hotbar." + i + " with minecraft:" + items[i]);
            context.waitTicks(200);
            Shaders.use(context);
            quiet();
            view(3.5, 1.5, 158, -4);
            film.start(Path.of(file));
            play();
            film.stop();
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

    private void play() {
        film.say(null, "Your schematic stands in the world");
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
        film.hold(1.6);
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
