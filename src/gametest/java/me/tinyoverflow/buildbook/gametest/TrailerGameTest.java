package me.tinyoverflow.buildbook.gametest;

import static me.tinyoverflow.buildbook.gametest.Player.active;
import static me.tinyoverflow.buildbook.gametest.Player.check;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookbinderScreen;
import me.tinyoverflow.bookbinder.api.Design;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.bookbinder.internal.selection.SelectionTool;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.book.SchematicView;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.gametest.film.Film;
import me.tinyoverflow.buildbook.preview.Marks;
import me.tinyoverflow.buildbook.preview.Preview;
import me.tinyoverflow.buildbook.schematic.SchematicFiles;
import me.tinyoverflow.buildbook.settings.Config;
import me.tinyoverflow.buildbook.site.SitePicker;
import me.tinyoverflow.buildbook.site.Sites;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;

/** Plays the trailer and records it to the file in VIDEO. Needs Stashbook. */
public final class TrailerGameTest extends GalleryGameTest {
    private static final Vec3 HEART = new Vec3(.5, FLOOR + 9, -11.5);
    private static final String MILL = "Windmill.schem";
    private static final String HOUSE = "Lake house.schem";
    private static final int LEFT = InputConstants.MOUSE_BUTTON_LEFT, RIGHT = InputConstants.MOUSE_BUTTON_RIGHT;

    private Film film;
    private Path desktop;
    private Project project;
    private Site.Drawing drawing;

    @Override
    public void runTest(ClientGameTestContext context) {
        String file = System.getenv("VIDEO");
        if (file == null) return;
        this.context = context;
        player = new Player(context);
        film = new Film(context);
        int height = Integer.parseInt(System.getenv().getOrDefault("VIDEO_HEIGHT", "1080"));
        try (var world = createWorld()) {
            game = world;
            player.window(height * 16 / 9, height, height / 360);
            for (String command : List.of("gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule show_advancement_messages false", "recipe give @a *", "time set 2500")) run(command);
            glade();
            player.run(client -> me.tinyoverflow.bookbinder.internal.Config.get().setDesign(Design.LIGHT));
            files();
            run("gamemode survival @a");
            chest = List.of("2 white_wool 30", "4 bread 12", "10 mangrove_stairs 40", "13 coal 31", "15 spruce_log 32", "21 lantern 2");
            storage();
            shifted();
            context.waitTicks(200);
            Shaders.use(context);
            quiet();
            view(6.6, -2.2, 140, 8);
            film.start(Path.of(file));
            try {
                hook();
                film.cut(this::empty);
                name();
                film.cut(this::beforeBook);
                bring();
                place();
                list();
                film.cut(this::half);
                build();
                layers();
                stair();
                film.cut(this::own);
                save();
                film.cut(this::beside);
                again();
                film.cut(this::beforeLapse);
                lapse();
                film.cut(this::evening);
                end();
                film.fadeOut(1.4);
                film.stop();
            } catch (Throwable error) {
                // Minecraft can crash while it closes the world, and hide this one
                error.printStackTrace();
                Film.abort();
                throw error;
            }
        }
    }

    // Before the film

    /** Two files that are there already, and the one that is dragged in. */
    private void files() {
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
        fill(-1, 60, -13, 1, 63, -11, "air");
        try {
            Files.move(folder.resolve(mill), desktop.resolve(MILL));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        run("kill @e[type=item]");
    }

    // The scenes

    /** The front wall stands one block too far outside. */
    private void shifted() {
        house();
        fill(-5, 3, -7, 5, 3, -7, "air");
        fill(-5, 4, -8, 5, 4, -8, "air");
        fill(-5, 5, -9, 5, 5, -9, "air");
        fill(-3, 1, -8, 3, 3, -8, "air");
        set(0, 0, -8, "stone_bricks");
        fill(-3, 1, -7, 3, 3, -7, "oak_planks");
        fill(-2, 2, -7, -1, 2, -7, "glass");
        fill(1, 2, -7, 2, 2, -7, "glass");
        fill(0, 1, -7, 0, 2, -7, "air");
        run("item replace entity @p hotbar.0 with minecraft:oak_planks 23");
        run("item replace entity @p hotbar.1 with minecraft:spruce_stairs 31");
        run("item replace entity @p hotbar.2 with minecraft:iron_axe");
        run("kill @e[type=item]");
    }

    private void hook() {
        film.look(new Vec3(1, FLOOR + 2, -8), 3);
        film.walk(5.6, -3.2, .03);
        film.fadeIn(1);
        film.voice("hook");
        film.cue(2.4);
        // The corner where it does not fit
        film.look(new Vec3(3.4, FLOOR + 1.2, -7.2), 1.8);
        film.walk(6.6, -5.6, .06);
        film.pause(.15);
        film.voice("yeah");
        film.look(new Vec3(2.6, FLOOR + .8, -6.8), 1);
        film.cue(1.1);
        film.look(new Vec3(4.6, FLOOR, -5.8), 1.2);
        film.pause(.2);
    }

    private void empty() {
        clear();
        run("clear @a");
        run("gamemode spectator @a");
        run("tp @a 3 " + (FLOOR + 2.5) + " 6 172 -2");
        context.waitTicks(60);
        quiet();
        film.drone();
    }

    private void name() {
        film.look(new Vec3(.5, FLOOR + 7, -14), .1);
        film.fly(new Vec3(-1, FLOOR + 5, 4), 6);
        film.title(true);
        film.fadeIn(.7);
        film.voice("name");
        film.pause(1.1);
        film.title(false);
        film.hold(.5);
    }

    private void beforeBook() {
        film.land();
        run("gamemode survival @a");
        String[] items = {"stone_bricks 40", "calcite 24", "spruce_planks 16", "stone_brick_stairs 3", "iron_axe 1"};
        for (int i = 0; i < items.length; i++) run("item replace entity @p hotbar." + i + " with minecraft:" + items[i]);
        view(4.5, .5, 180, -3);
    }

    private void bring() {
        // Straight ahead, because the mill appears in front of the player
        film.look(new Vec3(4.5, FLOOR + 3, -11.5), 2);
        film.fadeIn(.7);
        film.hold(.2);
        press(InputConstants.KEY_J);
        context.waitForScreen(BuildScreen.class);
        film.hold(.5);
        point(tab(BuildScreen.SCHEMATICS));
        film.click();
        film.voice("bring");
        double[] size = player.get(client -> new double[] {client.getWindow().getWidth(), client.getWindow().getHeight()});
        film.point(size[0] - 4, size[1] * .3);
        film.carry(MILL);
        film.say(null, "Drop in a .litematic, .schem or .nbt");
        var rows = player.area(player.widget(it -> it.schematics.left, "list"));
        point(new Area(rows.x() + 20, rows.y() + 50, 40, 20));
        film.hold(.15);
        film.carry(null);
        player.run(client -> client.mouseHandler.onDrop(client.getWindow().handle(), List.of(desktop.resolve(MILL).toString())));
        film.until(client -> client.gui.screen() instanceof BuildScreen book && book.schematics.getSelected() != null && book.schematics.getSelected().path().equals(MILL), 60);
        var view = (SchematicView) player.widget(it -> it.schematics.right, "view");
        film.until(client -> view.isReady(), 200);
        film.pause(.2);
        film.voice("look");
        film.say(null, "Look at it from every side");
        var area = player.area(view);
        point(new Area(area.x() + area.w() / 2 + 28, area.y() + area.h() / 2, 10, 10));
        context.getInput().scroll(1);
        film.grab();
        point(new Area(area.x() + area.w() - 14, area.y() + area.h() / 2 + 6, 10, 10));
        // Ends with the sails at the front
        point(new Area(area.x() + 14, area.y() + area.h() / 2 - 6, 10, 10));
        film.release();
        film.pause(.2);
        point(player.area(player.widget(it -> it.schematics.right, "place")));
        film.click();
    }

    private Vec3 eye() { return player.get(client -> client.getCameraEntity().getEyePosition()); }

    private void place() {
        context.waitFor(client -> SelectionTool.isActive() && client.gui.screen() == null);
        film.say(null, "Place it with arrows and a ring");
        film.until(client -> Preview.isReady(), 200);
        player.run(client -> check(SelectionTool.getBox().equals(new BlockBox(-1, FLOOR, -19, 9, FLOOR + 17, -5)), "It starts at " + SelectionTool.getBox()));
        film.voice("world");
        // Exactly between the two places, so it slides sideways and keeps its distance
        film.look(HEART.add(3, 0, 0), 2);
        film.fly(new Vec3(2.5, FLOOR + 13, 8.5), 2.6);
        film.hold(2.4);
        film.aim(HEART.add(4, 0, 0));
        film.hold(.2);
        film.voice("drag");
        film.grab();
        film.hold(.15);
        film.look(HEART, 1.5);
        film.hold(1.6);
        film.settle();
        film.hold(.1);
        film.release();
        film.hold(.2);
        player.run(client -> check(SelectionTool.getBox().equals(new BlockBox(-5, FLOOR, -19, 5, FLOOR + 17, -5)), "It is at " + SelectionTool.getBox()));
        film.voice("turn");
        double size = 1.25 * Math.max(1, Math.sqrt(eye().distanceTo(HEART) / 10));
        film.look(HEART.add(0, 0, 22 / 16.0 * size), .6);
        film.settle();
        film.hold(.15);
        context.getInput().pressMouse(LEFT);
        film.hold(1.2);
        player.run(client -> check(SelectionTool.getPlacement().turns() == 1, "Not turned: " + SelectionTool.getPlacement()));
        film.look(HEART.add(0, 1, 0), 1.4);
        film.fly(new Vec3(-3, FLOOR + 9, 9), 2.2);
        film.pause(.5);
        drawing = new Site.Drawing(MILL, player.get(client -> SelectionTool.getPlacement()));
        check(drawing.placement().box().equals(new BlockBox(-7, FLOOR, -17, 7, FLOOR + 17, -7)), "Placed at " + drawing);
        context.getInput().pressMouse(RIGHT);
        context.waitForScreen(BuildScreen.class);
        film.land();
        project = player.get(client -> active());
        check(player.get(client -> project.getSite() instanceof Site.Plan), "Another project is active: " + project.getName());
        film.hold(.6);
    }

    private void list() {
        film.voice("list");
        film.say(null, "The list writes itself");
        point(tab(BuildScreen.NOTE));
        film.click();
        film.pause(.1);
        film.voice("need");
        point(player.entry(it -> it.note.left, "list", 2));
        film.click();
        film.cue(1.2);
        point(legend(1));
        film.pause(0);
        film.voice("stash");
        point(legend(2));
        film.pause(.2);
        press(InputConstants.KEY_ESCAPE);
        film.say("H", "Find it with Stashbook");
        film.hold(.2);
        press(InputConstants.KEY_H);
        film.look(new Vec3(-3.4, FLOOR + .6, -4.4), 1.4);
        film.walk(-2.2, -2.6, .1);
        film.arrive();
        film.settle();
        film.hold(.2);
        context.getInput().pressMouse(RIGHT);
        film.until(client -> client.gui.screen() instanceof AbstractContainerScreen<?>, 40);
        film.hold(1.5);
        press(InputConstants.KEY_ESCAPE);
        press(InputConstants.KEY_H);
    }

    /** The first layers stand, except for a piece of the wall at the front. One of the steps is the wrong way round. */
    private void half() {
        var all = Windmill.blocks();
        all.keySet().removeIf(it -> it.getY() > 1 && !(it.getX() == 0 && it.getZ() == 4 && it.getY() == 2) || it.getY() == 1 && it.getZ() == 4 && it.getX() != 0);
        put(all, MIDDLE, Rotation.NONE);
        set(1, 0, -7, "stone_brick_stairs[facing=south]");
        run("clear @a");
        run("effect give @a minecraft:haste infinite 3 true");
        run("item replace entity @p hotbar.0 with minecraft:stone_bricks 24");
        run("item replace entity @p hotbar.1 with minecraft:stone_brick_stairs 3");
        run("item replace entity @p hotbar.2 with minecraft:netherite_pickaxe[enchantments={\"minecraft:efficiency\":5}]");
        view(-1.5, -2.2, 190, 5);
        player.press(InputConstants.KEY_1);
        context.waitTicks(60);
        quiet();
    }

    private void build() {
        film.look(new Vec3(-.8, FLOOR + 1.6, -8), 1.5);
        film.walk(-.4, -4.2, .07);
        film.fadeIn(.7);
        film.say(null, "Every block in the right place counts");
        film.voice("build");
        film.hold(.3);
        film.arrive();
        brick(-2);
        brick(-1);
        film.voice("count");
        film.walk(.9, -4.2, .07);
        brick(1);
        brick(2);
        film.pause(.3);
        player.run(client -> check(active().getSite().getTally().get("minecraft:stone_bricks").built() >= 80, "Built: " + active().getSite().getTally().get("minecraft:stone_bricks")));
    }

    /** On top of the row below. */
    private void brick(int x) {
        film.aimFast(new Vec3(x + .5, FLOOR + 1, -7.55));
        context.getInput().pressMouse(RIGHT);
        film.hold(.15);
        player.run(client -> check(client.level.getBlockState(new BlockPos(x, FLOOR + 1, -8)).is(Blocks.STONE_BRICKS), "No brick at " + x + ", but looking at " + client.hitResult.getLocation()));
    }

    private void layers() {
        film.say(null, "All of it, or layer by layer");
        film.voice("much");
        film.look(new Vec3(.6, FLOOR + 6.5, -10), 1.4);
        film.walk(.5, 2.4, .2);
        film.arrive();
        press(InputConstants.KEY_J);
        context.waitForScreen(BuildScreen.class);
        film.hold(.3);
        point(tab(BuildScreen.PROJECTS));
        film.click();
        var row = player.area(player.widget(it -> it.projects.right, "height"));
        point(new Area(row.x() + row.w() - 12, row.y() + 14, 8, 8));
        film.voice("layer");
        film.grab();
        point(new Area(row.x() + row.w() / 6, row.y() + 14, 8, 8));
        film.release();
        film.hold(.4);
        press(InputConstants.KEY_ESCAPE);
        film.look(new Vec3(.6, FLOOR + 3, -10), 1);
        film.hold(2);
        player.run(client -> check(((Site.Plan) active().getSite()).getHeight() < 8, "Layers: " + ((Site.Plan) active().getSite()).getHeight()));
    }

    private void stair() {
        film.say(null, "Wrong blocks get a sign");
        film.voice("stair");
        var step = new Vec3(1.5, FLOOR + .5, -6.5);
        film.look(step, 1.1);
        film.walk(1.2, -3.4, .2);
        film.pause(0);
        film.voice("wrong");
        film.settle();
        film.pause(0);
        film.voice("tells");
        film.arrive();
        film.pause(.4);
        player.run(client -> check(Marks.getLooked() != null, "No sign"));
        press(InputConstants.KEY_3);
        film.hold(.2);
        context.getInput().holdKey(options -> options.keyAttack);
        film.until(client -> client.level.getBlockState(new BlockPos(1, FLOOR, -7)).isAir(), 60);
        context.getInput().releaseKey(options -> options.keyAttack);
        film.voice("later");
        press(InputConstants.KEY_2);
        film.aimFast(new Vec3(1.5, FLOOR, -6.4));
        context.getInput().pressMouse(RIGHT);
        film.hold(.3);
        player.run(client -> check(client.level.getBlockState(new BlockPos(1, FLOOR, -7)).equals(Windmill.blocks().get(new BlockPos(1, 0, 5))), "The step is " + client.level.getBlockState(new BlockPos(1, FLOOR, -7))));
        film.look(new Vec3(.8, FLOOR + 1.6, -8), 1.4);
        film.pause(.6);
    }

    /** Another building, already marked, but a bit too high. */
    private void own() {
        clear();
        for (String it : List.of("-4 0 -5", "-6 0 -6", "-5 0 -5")) set(Integer.parseInt(it.split(" ")[0]), 0, Integer.parseInt(it.split(" ")[2]), "air");
        run("kill @e[type=item]");
        run("clear @a");
        run("effect clear @a");
        run("time set 4000");
        player.run(client -> {
            ((Site.Plan) project.getSite()).setHeight(Site.Plan.ALL);
            Sites.clear(project);
            Config.NOTE.set(Config.Note.OFF);
        });
        view(.5, 3.5, 180, 0);
        mark();
        house();
        set(-1, 1, -7, "wall_torch[facing=south]");
        stare(new Vec3(9, FLOOR + 9, 3), new Vec3(.5, FLOOR + 5, -10.5));
        context.waitTicks(40);
    }

    private void save() {
        film.look(new Vec3(.5, FLOOR + 6, -10.5), 1);
        film.fly(new Vec3(6.5, FLOOR + 9.5, 4.5), 3);
        film.fadeIn(.7);
        film.voice("proud");
        film.say(null, "Save your own builds");
        film.hold(.6);
        film.aim(new Vec3(.5, FLOOR + 11, -10.5));
        film.voice("save");
        film.grab();
        film.look(new Vec3(.5, FLOOR + 8, -10.5), 1);
        film.hold(1.1);
        film.settle();
        film.release();
        film.hold(.3);
        player.run(client -> check(SelectionTool.getBox().height() == 8, "Height: " + SelectionTool.getBox()));
        context.getInput().pressMouse(RIGHT);
        context.waitForScreen(BuildScreen.class);
        film.land();
        var button = player.widget(it -> it.schematics.left, "save");
        film.until(client -> button.getOverlay().acceptsClick(true), 60);
        film.hold(.2);
        film.type("Lake house");
        film.hold(.3);
        press(InputConstants.KEY_RETURN);
        film.until(client -> client.gui.screen() instanceof BuildScreen book && book.schematics.getSelected() != null && book.schematics.getSelected().path().equals(HOUSE), 100);
        film.hold(1.6);
    }

    /** The same house a second time, next to the first one. */
    private void beside() {
        player.close();
        view(8.5, 7.5, 180, 0);
        quiet();
        var schematic = SchematicFiles.read(HOUSE).join();
        player.run(client -> SitePicker.placeNew(HOUSE, schematic));
        context.waitFor(client -> SelectionTool.isActive() && Preview.isReady());
        stare(new Vec3(9.3, FLOOR + 11, 13), middle().subtract(0, 1, 0));
        context.waitTicks(40);
    }

    private Vec3 middle() {
        return player.get(client -> {
            var box = SelectionTool.getBox();
            return new Vec3((box.minX() + box.maxX() + 1) / 2.0, (box.minY() + box.maxY() + 1) / 2.0, (box.minZ() + box.maxZ() + 1) / 2.0);
        });
    }

    private void again() {
        var from = middle();
        film.look(from, .1);
        film.fadeIn(.7);
        film.voice("again");
        film.settle();
        film.grab();
        film.look(new Vec3(.5, from.y, 1.5), 1.5);
        film.hold(1.6);
        film.settle();
        film.release();
        film.look(new Vec3(.5, FLOOR + 3, -4), 1.6);
        film.pause(1);
    }

    private void beforeLapse() {
        player.run(client -> SelectionTool.cancel());
        context.waitTicks(5);
        player.close();
        clear();
        run("gamemode spectator @a");
        run("time set 1500");
        player.run(client -> {
            Session.getNotebook().setActive(project);
            Sites.choose(project, drawing);
            Config.NOTE.set(Config.Note.PAPER);
        });
        run("tp @a 11 " + (FLOOR + 3) + " 5 150 -10");
        context.waitTicks(80);
        context.waitFor(client -> Preview.isReady());
        quiet();
        film.drone();
    }

    /** Block by block, while the sun wanders to the evening. */
    private void lapse() {
        var all = Windmill.blocks();
        var order = Windmill.order(all);
        film.look(HEART, .1);
        film.fly(new Vec3(-10, FLOOR + 10, 5), 15);
        film.say(null, "Client-side: works on any server");
        int ticks = 230;
        film.fadeIn(.7);
        film.voice("free");
        for (int i = 0; i < ticks; i++) {
            int from = order.size() * i / ticks, to = order.size() * (i + 1) / ticks;
            var part = order.subList(from, to);
            game.getServer().runOnServer(server -> {
                for (BlockPos pos : part) server.overworld().setBlock(MIDDLE.offset(pos), all.get(pos), flags(all.get(pos)));
            });
            run("time set " + (1500 + 10300 * (i + 1) / ticks));
            film.hold(.05);
        }
        film.pause(1.3);
        player.run(client -> {
            for (var it : project.getMaterials()) check(project.getSite().getTally().get(it.getItem()).built() == it.getGoal(), it.getItem() + ": " + project.getSite().getTally().get(it.getItem()) + " of " + it.getGoal());
        });
    }

    private void evening() {
        player.run(client -> Config.NOTE.set(Config.Note.OFF));
        put(Windmill.blocks(), MIDDLE, Rotation.NONE);
        run("time set 12300");
        run("tp @a 5 " + (FLOOR + 4.5) + " 5 165 -12");
        context.waitTicks(80);
        quiet();
        film.drone();
    }

    private void end() {
        // The title stands in the sky, above the roof
        film.look(HEART.add(0, 6.5, 0), 4);
        film.fly(new Vec3(-1, FLOOR + 10, 13), 8);
        film.fadeIn(.9);
        film.hold(.8);
        film.title(true);
        film.voice("outro");
        film.pause(.1);
        film.voice("links");
        film.pause(2.4);
    }

    // Small things

    private Area tab(Identifier id) { return player.get(client -> ((BookbinderScreen) client.gui.screen()).getTabArea(id)); }

    /** The colored square and the word for built, carried, stored or missing. */
    private Area legend(int part) {
        var area = player.get(client -> Player.tree(((BuildScreen) client.gui.screen()).note.right.widgets()).stream()
            .filter(it -> it.getClass().getSimpleName().equals("Legend")).findFirst().orElseThrow().getArea());
        return new Area(area.x() + part % 2 * (area.w() + 8) / 2 + 4, area.y() + part / 2 * 12, 30, 14);
    }

    private void press(int key) {
        context.getInput().pressKey(key);
        context.waitTicks(2);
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
