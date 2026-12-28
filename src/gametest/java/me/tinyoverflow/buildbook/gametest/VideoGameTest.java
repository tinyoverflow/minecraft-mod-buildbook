package me.tinyoverflow.buildbook.gametest;

import static me.tinyoverflow.buildbook.gametest.Player.active;
import static me.tinyoverflow.buildbook.gametest.Player.check;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.function.Function;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookbinderScreen;
import me.tinyoverflow.bookbinder.api.Design;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.ItemPicker;
import me.tinyoverflow.bookbinder.api.widget.NumberField;
import me.tinyoverflow.bookbinder.api.xml.XmlPage;
import me.tinyoverflow.buildbook.ItemIds;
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
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;

/** Plays the tutorial and records it to the file in VIDEO. Needs Litematica and Stashbook. */
public final class VideoGameTest extends GalleryGameTest {
    /** A glade in a flower forest, between a river and mountains. */
    private static final String SEED = "2056734";
    static final int GROUND = 65;

    private Film film;

    @Override
    public void runTest(ClientGameTestContext context) {
        String file = System.getenv("VIDEO");
        if (file == null) return;
        this.context = context;
        player = new Player(context);
        film = new Film(context);
        int height = Integer.parseInt(System.getenv().getOrDefault("VIDEO_HEIGHT", "1080"));
        try (var world = context.worldBuilder().adjustSettings(creator -> {
            creator.setWorldType(new WorldCreationUiState.WorldTypeEntry(creator.getSettings().worldgenLoadContext().lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.NORMAL)));
            creator.setSeed(SEED);
        }).create()) {
            game = world;
            player.window(height * 16 / 9, height, height / 360);
            for (String command : List.of("gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule show_advancement_messages false", "recipe give @a *", "time set 2500")) run(command);
            glade();
            player.run(client -> {
                me.tinyoverflow.bookbinder.internal.Config.get().setDesign(Design.LIGHT);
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
            barrel = "cobblestone";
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
                // Minecraft can crash while it closes the world, and hide this one
                error.printStackTrace();
                Film.abort();
                throw error;
            }
        }
    }

    /** Makes space for the house and the camera, and leaves the rest as it is. */
    private void glade() {
        player.run(client -> client.options.renderDistance().set(20));
        run("tp @a 0.5 " + (FLOOR + 1) + " 0.5 180 0");
        run("gamemode spectator @a");
        context.waitTicks(200);
        game.getServer().runOnServer(server -> {
            var level = server.overworld();
            var trunks = new ArrayDeque<BlockPos>();
            for (BlockPos pos : BlockPos.betweenClosed(-12, FLOOR - 1, -18, 11, FLOOR + 25, 9)) if (level.getBlockState(pos).is(BlockTags.LOGS)) trunks.add(pos.immutable());
            while (!trunks.isEmpty()) {
                BlockPos pos = trunks.poll();
                if (!level.getBlockState(pos).is(BlockTags.LOGS)) continue;
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                for (BlockPos next : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) if (level.getBlockState(next).is(BlockTags.LOGS)) trunks.add(next.immutable());
            }
        });
        // The leaves fall by themselves
        run("gamerule random_tick_speed 4000");
        context.waitTicks(100);
        run("gamerule random_tick_speed 0");
        game.getServer().runOnServer(server -> {
            var level = server.overworld();
            var air = Blocks.AIR.defaultBlockState();
            for (int x = -10; x <= 9; x++) for (int z = -17; z <= 7; z++) {
                boolean flat = level.getBlockState(new BlockPos(x, FLOOR - 1, z)).is(Blocks.GRASS_BLOCK) && !level.getBlockState(new BlockPos(x, FLOOR, z)).isSolidRender();
                boolean used = x >= -7 && x <= 6 && z <= 5;
                if (flat && !used) continue;
                for (int y = FLOOR + 4; y >= FLOOR; y--) level.setBlock(new BlockPos(x, y, z), air, 18);
                if (flat) continue;
                level.setBlock(new BlockPos(x, FLOOR - 1, z), Blocks.GRASS_BLOCK.defaultBlockState(), 18);
                for (int y = FLOOR - 2; y > FLOOR - 5; y--) if (!level.getBlockState(new BlockPos(x, y, z)).isSolidRender()) level.setBlock(new BlockPos(x, y, z), Blocks.DIRT.defaultBlockState(), 18);
            }
        });
        for (String flower : List.of("-7 -3 orange_tulip", "-8 -1 orange_tulip", "-9 -4 white_tulip", "-7 -8 azure_bluet", "-6 -2 short_grass", "-8 -5 short_grass", "6 -6 orange_tulip", "7 -4 short_grass", "7 -7 white_tulip", "-2 -5 oxeye_daisy", "8 -2 orange_tulip", "6 -9 short_grass")) {
            String[] it = flower.split(" ");
            set(Integer.parseInt(it[0]), 0, Integer.parseInt(it[1]), it[2] + " keep");
        }
        run("kill @e[type=!player]");
        run("gamemode creative @a");
        run("tp @a 0.5 " + FLOOR + " 0.5 180 0");
        context.waitTicks(400);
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
        String[] items = {"glass 4", "oak_planks 20", "oak_door 1", "spruce_stairs 16", "iron_axe 1"};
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
        // Some seconds to arrive, before somebody speaks
        film.look(HOUSE, 5);
        film.walk(2.4, 4.6, .012);
        film.fadeIn(1.6);
        film.title(true);
        film.hold(3.4);
        film.title(false);
        film.hold(.9);
        film.voice("intro");
        film.walk(3.5, 1.9, .04);
        film.cue(3.6);
        // Back to the chests
        film.look(new Vec3(-3.4, FLOOR + .8, -5), 1.8);
        film.walk(2.4, .6, .06);
        film.cue(7.2);
        film.look(new Vec3(1.5, FLOOR + 1.6, -8), 1.8);
        film.walk(3.5, 1.4, .05);
        film.cue(9);
        film.say(null, "Buildbook: a shopping list for your builds");
        film.pause(1);
        film.arrive();
        film.voice("list");
        film.cue(1.4);
        film.say("J", "Create a project");
        film.cue(2.2);
        press(InputConstants.KEY_J);
        context.waitForScreen(BuildScreen.class);
        film.cue(3);
        point(tab(BuildScreen.PROJECTS));
        film.click();
        film.hold(.2);
        point(player.area(player.widget(it -> it.projects.left, "create")));
        film.click();
        film.voice("name");
        // It has the focus already, but the tooltip of the button would be in the way
        point(player.area(player.widget(it -> it.projects.right, "name")));
        film.cue(1.1);
        film.type("Lake house");
        film.pause(.4);
        film.say(null, "Write down what you need");
        film.voice("plus");
        note(it -> it.projects.right, "oak log", "20", "minecraft:oak_log", () -> film.cue(3), () -> film.voice("twenty"));
        film.voice("active");
        film.cue(.3);
        point(player.area(player.widget(it -> it.projects.right, "activate")));
        film.click();
        film.pause(.4);
        player.run(client -> check(active().getName().equals("Lake house"), "Active: " + active().getName()));
        point(tab(BuildScreen.NOTE));
        film.click();
        film.voice("here");
        film.cue(1.9);
        note(it -> it.note.left, "spruce stairs", "72", "minecraft:spruce_stairs", () -> film.cue(4.5), () -> film.voice("forty"));
        film.pause(.5);
        press(InputConstants.KEY_ESCAPE);

        film.say(null, "What you collect counts right away");
        film.hold(.3);
        film.voice("stays");
        film.cue(.8);
        film.look(new Vec3(5.2, FLOOR + 1.6, 1.6));
        film.hold(.4);
        press(InputConstants.KEY_5);
        film.walk(3.2, 1.7);
        film.arrive();
        film.aim(new Vec3(5.1, FLOOR + 1.55, 1.6));
        film.voice("grab");
        chop(1);
        film.aim(new Vec3(5.1, FLOOR + .6, 1.4));
        film.voice("another");
        chop(0);
        film.look(new Vec3(5.9, FLOOR + .4, 1.4), 1);
        film.walk(4.7, 1.5);
        film.arrive();
        film.hold(.4);
        // It may have jumped too far away
        if (player.get(client -> carriedLogs() < 2)) run("tp @e[type=item] @p");
        film.until(client -> carriedLogs() == 2, 100);
        film.voice("counts");
        film.look(HOUSE);
        film.hold(.3);
        film.walk(3.6, 1.2);
        film.arrive();
        film.settle();
        film.pause(.6);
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

    private Area tab(Identifier id) { return player.get(client -> ((BookbinderScreen) client.gui.screen()).getTabArea(id)); }

    /** Both pages can add something: the list, and the one of a project. */
    private void note(Function<BuildScreen, XmlPage> page, String search, String goal, String item, Runnable opened, Runnable added) {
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

    private void corners() {
        film.voice("where");
        film.cue(1.2);
        film.say("J", "Mark your building site");
        film.cue(2.4);
        film.stay();
        press(InputConstants.KEY_J);
        context.waitForScreen(BuildScreen.class);
        film.hold(.9);
        point(tab(BuildScreen.PROJECTS));
        film.click();
        var site = player.widget(it -> it.projects.right, "site");
        point(player.area(site));
        film.click();
        var sheet = player.get(client -> site.getOverlay());
        context.waitFor(client -> sheet.acceptsClick(true));
        film.hold(.6);
        // The second and last choice, because there is no schematic yet
        var area = player.get(client -> sheet.getArea());
        point(new Area(area.x(), area.y() + area.h() / 2, area.w(), area.h() / 2));
        // The mod explains the rest itself
        film.say(null, null);
        film.click();
        context.waitFor(client -> CornerPicker.isFlying());
        film.hold(.3);
        // First forwards, otherwise it would pass through the own head
        film.look(new Vec3(-2, FLOOR + 1.5, -8), 2);
        film.voice("camera");
        film.fly(new Vec3(0, FLOOR + 5, -1.5), 2.6);
        film.hold(1.6);
        film.fly(new Vec3(-7, FLOOR + 5.2, -2), 2.8);
        film.hold(.6);
        // The lower end of the post at the front
        film.voice("corner");
        film.look(new Vec3(-3.6, FLOOR + .5, -7), 2.2);
        film.hold(2.3);
        film.settle();
        film.hold(.6);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        film.hold(.9);
        // The upper end of the post on the other side
        film.voice("fly");
        film.fly(new Vec3(-7.5, FLOOR + 9, -.5), 2.8);
        film.hold(.3);
        film.look(new Vec3(4.45, FLOOR + 4, -13.45), 2.4);
        film.hold(.6);
        film.voice("opposite");
        film.hold(1.9);
        film.settle();
        film.hold(.7);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitForScreen(BuildScreen.class);
        var question = player.get(client -> ((BuildScreen) client.gui.screen()).projects.right.find("site", BookWidget.class).orElseThrow().getOverlay());
        context.waitFor(client -> question.acceptsClick(true));
        film.land();
        film.say(null, "What already stands there can count too");
        film.voice("noticed");
        film.pause(.1);
        film.voice("sure");
        point(player.get(client -> Player.tree(question.getChildren()).stream().filter(it -> it.getChildren().isEmpty()).toList().getLast().getArea()));
        film.click();
        context.waitFor(client -> !question.isShowing());
        player.run(client -> check(built("minecraft:oak_log") == 16, "The posts do not count"));
        player.run(client -> check(active().getSite() instanceof Site.Corners chosen && chosen.getBox().equals(Box.between(-4, FLOOR, -8, 4, FLOOR + 3, -14)), "Other corners: " + active().getSite()));
        film.pause(.8);
        press(InputConstants.KEY_ESCAPE);
        film.hold(.3);
        film.look(new Vec3(.5, FLOOR + 2, -8), 2);
        film.hold(1.5);
    }

    private void schematicScene() {
        film.say(null, "Litematica: your schematic is the list");
        film.look(new Vec3(1, FLOOR + 3.4, -9));
        film.walk(2.2, .6);
        film.fadeIn();
        film.voice("litematica");
        film.cue(2.4);
        film.look(new Vec3(0, FLOOR + 2.4, -9), 2);
        film.arrive();
        film.cue(4.4);
        film.say("J", "Choose it as the building site");
        film.pause(.2);
        press(InputConstants.KEY_J);
        context.waitForScreen(BuildScreen.class);
        film.hold(.9);
        point(tab(BuildScreen.PROJECTS));
        film.click();
        film.hold(.3);
        film.voice("pick");
        var site = player.widget(it -> it.projects.right, "site");
        point(player.area(site));
        film.click();
        var sheet = player.get(client -> site.getOverlay());
        context.waitFor(client -> sheet.acceptsClick(true));
        film.hold(.6);
        // The third choice, after none and two corners
        var button = player.area(site);
        point(new Area(button.x() - 100, button.y() + 18 + 58, 60, 24));
        film.click();
        player.run(client -> check(active().getSite() instanceof Site.Plan, "No schematic chosen: " + active().getSite()));
        film.say(null, "All materials are now on your list");
        film.voice("there");
        film.pause(.3);
        point(tab(BuildScreen.NOTE));
        film.click();
        film.hold(.9);
        point(player.entry(it -> it.note.left, "list", 1));
        film.click();
        film.say(null, "Built, carried and stored: it all counts");
        film.voice("planks");
        double[] when = {.9, 2.9, 4.6};
        for (int i = 0; i < 3; i++) {
            film.cue(when[i]);
            point(legend(i));
        }
        film.pause(0);
        film.voice("short");
        film.cue(.6);
        point(legend(3));
        film.pause(.5);
        press(InputConstants.KEY_ESCAPE);

        film.say(null, "Every block in the right place counts");
        film.voice("build");
        long before = built("minecraft:glass");
        film.look(new Vec3(3.2, FLOOR + 1.2, -7.5));
        film.walk(3, -4.6, .085);
        film.hold(.8);
        press(InputConstants.KEY_1);
        // Row by row along the wall, always a step ahead of the next block
        place(3.5, FLOOR + 1, -7.45, 3, 1);
        film.voice("windows");
        film.walk(2, -4.6, .08);
        place(2.55, FLOOR + 1, -7.4, 2, 1);
        place(4, FLOOR + 2.4, -7.45, 3, 2);
        film.walk(1, -4.7, .08);
        place(3, FLOOR + 2.45, -7.5, 2, 2);
        press(InputConstants.KEY_2);
        place(1.5, FLOOR + 1, -7.45, 1, 1);
        film.walk(.1, -4.6, .08);
        place(-.45, FLOOR + 1, -7.4, -1, 1);
        press(InputConstants.KEY_3);
        film.voice("door");
        place(.4, FLOOR, -7.45, 0, 0);
        press(InputConstants.KEY_2);
        film.pause(.2);
        film.voice("couple");
        film.walk(-.5, -4.6, .08);
        place(2, FLOOR + 2.45, -7.5, 1, 2);
        place(1, FLOOR + 2.5, -7.55, 0, 2);
        film.look(new Vec3(1, FLOOR + 1.8, -8), 1.6);
        film.pause(.45);
        film.voice("position");
        film.walk(-.3, -2.9, .045);
        film.arrive();
        film.pause(.5);
        player.run(client -> check(Progress.of(active(), active().find("minecraft:glass").orElseThrow()).built() == before + 4, "The glass is not there"));
        // The blue part of the bar has grown
        long planks = built("minecraft:oak_planks");
        check(planks == 26, "Built planks: " + planks);
        film.stay();
        press(InputConstants.KEY_J);
        context.waitForScreen(BuildScreen.class);
        film.voice("grown");
        film.hold(.5);
        point(player.entry(it -> it.note.left, "list", 1));
        film.click();
        point(legend(0));
        film.pause(1);
        press(InputConstants.KEY_ESCAPE);
        film.hold(.3);

        film.voice("rest");
        film.stay();
        film.pause(.2);
        film.say("H", "See which chests have what you need");
        film.voice("chest");
        film.cue(.6);
        press(InputConstants.KEY_H);
        film.hold(.5);
        var chest = new Vec3(-3.4, FLOOR + .6, -4.4);
        film.look(chest, 1.6);
        film.hold(1.2);
        film.walk(-2.5, -2.7);
        film.pause(.2);
        film.say(null, "Knows your chests through Stashbook");
        film.voice("stashbook");
        film.arrive();
        film.settle();
        film.hold(.3);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        film.until(client -> client.gui.screen() instanceof AbstractContainerScreen<?>, 40);
        film.hold(.9);
        // The third slot of a chest with three rows
        double scale = player.get(client -> (double) client.getWindow().getGuiScale());
        int[] size = player.get(client -> new int[] {client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight()});
        film.point(((size[0] - 176) / 2 + 8 + 2 * 18 + 8) * scale, ((size[1] - 168) / 2 + 18 + 8) * scale);
        film.hold(.5);
        film.click();
        // Into the inventory
        film.point(((size[0] - 176) / 2 + 8 + 2 * 18 + 8) * scale, ((size[1] - 168) / 2 + 85 + 8) * scale);
        film.click();
        film.hold(.9);
        press(InputConstants.KEY_ESCAPE);
        film.hold(.3);
        film.look(new Vec3(.5, FLOOR + 2.2, -8), 2);
        film.walk(-1.2, -2.2, .05);
        film.pause(.6);
        film.cut(() -> {
            house();
            player.run(client -> fi.dy.masa.litematica.config.Configs.Visuals.ENABLE_PLACEMENT_BOXES_RENDERING.setBooleanValue(false));
            run("item replace entity @p hotbar.1 with air");
            view(5.5, 3.5, 150, -6);
            quiet();
        });
        film.look(new Vec3(.5, FLOOR + 3, -9), 2.5);
        film.walk(3.2, 1.2, .025);
        film.fadeIn();
        film.voice("end");
        film.cue(4);
        film.look(new Vec3(-1, FLOOR + 2.6, -9), 3);
        film.walk(1, 2.4, .025);
        film.pause(.15);
        film.say(null, "Client-side: works on any server");
        film.voice("server");
        film.pause(.2);
        film.voice("bye");
        film.pause(2.2);
    }

    /** The colored square and the word for built, carried, stored or missing. */
    private Area legend(int part) {
        var area = player.get(client -> Player.tree(((BuildScreen) client.gui.screen()).note.right.widgets()).stream()
            .filter(it -> it.getClass().getSimpleName().equals("Legend")).findFirst().orElseThrow().getArea());
        return new Area(area.x() + part % 2 * (area.w() + 8) / 2 + 4, area.y() + part / 2 * 12, 30, 14);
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
        film.aimFast(new Vec3(x, y, z));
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
