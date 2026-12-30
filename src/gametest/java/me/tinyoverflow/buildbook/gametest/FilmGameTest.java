package me.tinyoverflow.buildbook.gametest;

import static me.tinyoverflow.buildbook.gametest.Player.active;
import static me.tinyoverflow.buildbook.gametest.Player.check;

import me.tinyoverflow.buildbook.settings.Config;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;
import me.tinyoverflow.buildbook.Progress;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookbinderScreen;
import me.tinyoverflow.bookbinder.api.Design;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.ItemPicker;
import me.tinyoverflow.bookbinder.api.widget.NumberField;
import me.tinyoverflow.bookbinder.api.xml.XmlPage;
import me.tinyoverflow.bookbinder.internal.selection.SelectionTool;
import me.tinyoverflow.buildbook.ItemIds;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.gametest.film.Film;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;

/** What all videos have in common. */
abstract class FilmGameTest extends GalleryGameTest {
    static final Vec3 HEART = new Vec3(.5, FLOOR + 9, -11.5);
    static final String MILL = "Windmill.schem";
    static final String HOUSE = "Lake house.schem";
    static final int LEFT = InputConstants.MOUSE_BUTTON_LEFT, RIGHT = InputConstants.MOUSE_BUTTON_RIGHT;

    Film film;
    /** Where a file is dragged from. */
    Path desktop;

    /** Records the scenes to the file in VIDEO, and does nothing without one. */
    void play(ClientGameTestContext context, Runnable before, Runnable scenes) {
        String file = System.getenv("VIDEO");
        if (file == null) return;
        this.context = context;
        player = new Player(context);
        film = new Film(context);
        int height = Integer.parseInt(System.getenv().getOrDefault("VIDEO_HEIGHT", "1080"));
        try (var world = createWorld()) {
            game = world;
            if (Film.SHORT) {
                player.window(height * 9 / 16, height, height / 768);
                player.run(client -> client.options.fov().set(100));
            } else player.window(height * 16 / 9, height, height / 360);
            for (String command : List.of("gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule show_advancement_messages false", "recipe give @a *", "time set 2500")) run(command);
            glade();
            player.run(client -> me.tinyoverflow.bookbinder.internal.Config.get().setDesign(Design.LIGHT));
            run("gamemode survival @a");
            before.run();
            film.start(Path.of(file));
            try {
                scenes.run();
                film.stop();
            } catch (Throwable error) {
                // Minecraft can crash while it closes the world, and hide this one
                error.printStackTrace();
                Film.abort();
                throw error;
            }
        }
    }

    /** As soon as everything is there. */
    void shaders() {
        context.waitTicks(200);
        Shaders.use(context);
        quiet();
    }

    /** Two files that are there already, and the one that is dragged in. */
    void files() {
        var folder = emptyFolder();
        try {
            desktop = Files.createTempDirectory("desktop");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        // High above, where nothing is in the way. Turned, so that one click on the ring turns it to the player.
        var middle = MIDDLE.above(60);
        put(Windmill.blocks(), middle, Rotation.COUNTERCLOCKWISE_90);
        context.waitTicks(40);
        String mill = capture("Windmill", new BlockBox(-5, FLOOR + 60, -19, 5, FLOOR + 77, -5));
        fill(-5, 60, -19, 5, 77, -5, "air");
        well(middle);
        context.waitTicks(20);
        capture("Well", new BlockBox(-1, FLOOR + 60, -13, 1, FLOOR + 63, -11));
        removeWell();
        try {
            Files.move(folder.resolve(mill), desktop.resolve(MILL));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        run("kill @e[type=item]");
    }

    void empty() {
        clear();
        run("clear @a");
        run("gamemode spectator @a");
        run("tp @a 3 " + (FLOOR + 2.5) + " 6 172 -2");
        context.waitTicks(60);
        quiet();
        film.drone();
    }

    // In the book

    Area tab(Identifier id) { return player.get(client -> ((BookbinderScreen) client.gui.screen()).getTabArea(id)); }

    /** The colored square and the word for built, carried, stored or missing. */
    Area legend(int part) {
        var area = player.get(client -> Player.tree(((BuildScreen) client.gui.screen()).note.right.widgets()).stream()
            .filter(it -> it.getClass().getSimpleName().equals("Legend")).findFirst().orElseThrow().getArea());
        return new Area(area.x() + part % 2 * (area.w() + 8) / 2 + 4, area.y() + part / 2 * 12, 30, 14);
    }

    /** Both pages can add something: the list, and the one of a project. */
    void note(Function<BuildScreen, XmlPage> page, String search, String goal, String item, Runnable opened, Runnable added) {
        var add = player.widget(page, "add");
        point(player.area(add));
        film.click();
        var sheet = player.get(client -> add.getOverlay());
        context.waitFor(client -> sheet.acceptsClick(true));
        film.hold(.3);
        var picker = player.get(client -> (ItemPicker) Player.tree(sheet.getChildren()).stream().filter(it -> it instanceof ItemPicker).findFirst().orElseThrow());
        // Its search field has the focus already, but the tooltip of the button would be in the way
        var area = player.area(picker);
        point(new Area(area.x() + 60, area.y(), 40, 16));
        opened.run();
        film.type(search);
        film.hold(.6);
        int index = player.get(client -> picker.getFound().stream().map(ItemIds::of).toList().indexOf(item));
        int columns = (area.w() - 3) / 22;
        check(index >= 0 && index < 3 * columns, item + " is not in sight");
        point(new Area(area.x() + index % columns * 22, area.y() + 20 + index / columns * 22, 20, 20));
        film.hold(.5);
        film.click();
        context.waitFor(client -> !sheet.isShowing());
        film.hold(.3);
        added.run();
        film.hold(.2);
        // The number is marked already, so typing replaces it
        var amount = player.get(client -> {
            var book = (BuildScreen) client.gui.screen();
            if (page.apply(book) == book.note.left) return book.note.right.find("goal", BookWidget.class).orElseThrow().getArea();
            var list = book.projects.right.find("materials", BookWidget.class).orElseThrow();
            return Player.tree(list.getChildren()).stream().filter(it -> it instanceof NumberField).findFirst().orElseThrow().getArea();
        });
        point(new Area(amount.x() + amount.w() / 2 - 6, amount.y() + 12, 30, 12));
        film.hold(.3);
        film.type(goal);
        film.hold(.6);
        press(InputConstants.KEY_RETURN);
        player.run(client -> check(Session.getNotebook().getProjects().getLast().find(item).orElseThrow().getGoal() == Integer.parseInt(goal), "Wrong goal for " + item));
        film.hold(.6);
    }

    void press(int key) {
        context.getInput().pressKey(key);
        context.waitTicks(2);
    }

    void point(Area area) {
        double[] at = player.get(client -> {
            var book = (BookbinderScreen) client.gui.screen();
            double scale = client.getWindow().getGuiScale();
            return new double[] {book.screenX(area.getCenterX()) * scale, book.screenY(area.getCenterY()) * scale};
        });
        film.point(at[0], at[1]);
    }

    // In the world

    Vec3 eye() { return player.get(client -> client.getCameraEntity().getEyePosition()); }

    Vec3 middle() {
        return player.get(client -> {
            var box = SelectionTool.getBox();
            return new Vec3((box.minX() + box.maxX() + 1) / 2.0, (box.minY() + box.maxY() + 1) / 2.0, (box.minZ() + box.maxZ() + 1) / 2.0);
        });
    }

    double size() { return 1.25 * Math.max(1, Math.sqrt(eye().distanceTo(middle()) / 10)); }

    /** The head of the arrow to the east, or to the west with -1. */
    Vec3 arrow(int side) { return middle().add(side * size() * 13 / 16, 0, 0); }

    static long carriedLogs() { return Progress.of(active(), active().find("minecraft:oak_log").orElseThrow()).carried(); }

    void chop(int y) {
        context.getInput().holdKey(options -> options.keyAttack);
        film.until(client -> client.level.getBlockState(new BlockPos(5, FLOOR + y, 1)).isAir(), 100);
        context.getInput().releaseKey(options -> options.keyAttack);
        film.hold(.15);
    }

    /** A view from the air, without the note. */
    void shot(double x, double y, double z, int yaw, int pitch) {
        player.run(client -> Config.NOTE.set(Config.Note.OFF));
        run("gamemode spectator @a");
        run("tp @a " + x + " " + (FLOOR + y) + " " + z + " " + yaw + " " + pitch);
        context.waitTicks(80);
        quiet();
        film.drone();
    }

    void hotbar(String... items) {
        run("clear @a");
        for (int i = 0; i < items.length; i++) {
            var amount = items[i].matches(".* \\d+");
            run("item replace entity @p hotbar." + i + " with minecraft:" + items[i] + (amount ? "" : " 1"));
        }
    }

    void openBook() {
        film.stay();
        press(InputConstants.KEY_J);
        context.waitForScreen(BuildScreen.class);
        film.hold(.3);
    }

    /** Pulls the second house in front of the first one, by its arrows, so it stays at its height. */
    void pullInFront() {
        var west = arrow(-1);
        film.look(west, .7);
        film.settle();
        film.hold(.15);
        film.grab();
        film.look(west.subtract(8, 0, 0), 1.8);
        film.settle();
        film.hold(.1);
        film.release();
        film.hold(.2);
        // The arrows are only there on the way from the middle
        film.look(middle(), .8);
        film.settle();
        film.hold(.1);
        film.look(middle().add(0, 0, size() * 13 / 16), .6);
        film.settle();
        for (int i = 0; i < 3; i++) {
            context.getInput().scroll(1);
            film.hold(.3);
        }
        player.run(client -> check(SelectionTool.getBox().equals(new BlockBox(-5, FLOOR, -4, 5, FLOOR + 8, 4)), "The second house is at " + SelectionTool.getBox()));
    }

    /** On top of the row below. */
    void brick(int x) {
        film.aimFast(new Vec3(x + .5, FLOOR + 1, -7.55));
        context.getInput().pressMouse(RIGHT);
        film.hold(.15);
        player.run(client -> check(client.level.getBlockState(new BlockPos(x, FLOOR + 1, -8)).is(Blocks.STONE_BRICKS), "No brick at " + x + ", but looking at " + client.hitResult.getLocation()));
    }
}
