package me.tinyoverflow.buildbook.gametest;

import static me.tinyoverflow.buildbook.gametest.Player.active;
import static me.tinyoverflow.buildbook.gametest.Player.check;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.bookbinder.api.selection.Placement;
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
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;

/** Plays the trailer and records it to the file in VIDEO. Needs Stashbook. */
public final class TrailerGameTest extends FilmGameTest {
    private Project project;
    private Site.Drawing drawing;

    @Override
    public void runTest(ClientGameTestContext context) {
        play(context, () -> {
            files();
            chest = List.of("2 white_wool 30", "4 bread 12", "10 mangrove_stairs 40", "13 coal 31", "15 spruce_log 32", "21 lantern 2");
            storage();
            // An upright picture shows more of what is below the camera
            if (Film.SHORT) for (String it : List.of("leaves", "logs")) run("fill -20 " + FLOOR + " 1 20 " + (FLOOR + 25) + " 24 air replace #minecraft:" + it);
            put(Windmill.blocks(), MIDDLE, Rotation.NONE);
            player.run(client -> {
                var cabin = active();
                cabin.setName("Cabin");
                cabin.setIcon("minecraft:oak_door");
                cabin.add("minecraft:stone_bricks", 40);
                cabin.add("minecraft:spruce_stairs", 36);
                cabin.add("minecraft:glass", 12);
                Session.changed();
            });
            shaders();
            shot(6, 5, 11, 150, -12);
        }, () -> {
            if (System.getenv("VIDEO_THUMBNAIL") != null) {
                thumbnail();
                return;
            }
            if (Film.SHORT) {
                shorts(System.getenv("SHORT"));
                return;
            }
            hook();
            name();
            film.cut(this::beforeShopping);
            shopping();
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
        });
    }

    /** Pictures of the windmill without its sails, one per second and view. */
    private void thumbnail() {
        plan();
        beforeLapse();
        var all = Windmill.blocks();
        var order = Windmill.order(all);
        var part = order.subList(0, order.size() * 87 / 100);
        game.getServer().runOnServer(server -> {
            for (BlockPos pos : part) server.overworld().setBlock(MIDDLE.offset(pos), all.get(pos), flags(all.get(pos)));
        });
        run("time set 2500");
        player.run(client -> client.gui.hud.toggle());
        context.waitTicks(60);
        for (double[] view : new double[][] {{6, 5, 7, 143, 0}, {6, 4, 5, 142, -2}, {3, 5, 6, 152, 1}, {0, 6, 6, 163, 3}, {-3, 5, 6, 174, 1}, {8, 7, 5, 134, 5}}) {
            run("tp @a " + view[0] + " " + (FLOOR + view[1]) + " " + view[2] + " " + view[3] + " " + view[4]);
            film.hold(1);
        }
        player.run(client -> client.gui.hud.toggle());
    }

    /** The windmill as a project, without the way through the book. */
    private void plan() {
        put(Windmill.blocks(), MIDDLE.above(60), Rotation.NONE);
        context.waitTicks(40);
        capture("Windmill", new BlockBox(-7, FLOOR + 60, -17, 7, FLOOR + 77, -7));
        fill(-7, 60, -17, 7, 77, -7, "air");
        clear();
        player.run(client -> {
            project = Session.getNotebook().create();
            project.setName("Windmill");
            project.setIcon("minecraft:spruce_log");
            drawing = new Site.Drawing(MILL, Placement.of(new BlockBox(-7, FLOOR, -17, 7, FLOOR + 17, -7)));
            Session.changed();
        });
    }

    // Short videos for small screens. They reuse the scenes and the voice

    private void shorts(String name) {
        switch (name) {
            case "1" -> {
                hook();
                film.cut(() -> {
                    beforeShopping();
                    beforeBook();
                });
                bring();
                place();
                list();
            }
            case "2" -> {
                film.cut(() -> {
                    film.land();
                    plan();
                    player.run(client -> {
                        Session.getNotebook().setActive(project);
                        Sites.choose(project, drawing);
                        Config.NOTE.set(Config.Note.PAPER);
                    });
                    run("gamemode survival @a");
                    half();
                });
                film.look(new Vec3(-.8, FLOOR + 1.6, -8), 1);
                film.walk(-.4, -4.2, .07);
                film.voice("shine");
                film.cue(2.2);
                film.arrive();
                for (int x : new int[] {-2, -1, 1, 2}) {
                    if (x == 1) film.walk(.9, -4.2, .07);
                    brick(x);
                }
                film.pause(.5);
                stair();
                film.cut(this::beforeLapse);
                lapse();
            }
            default -> {
                film.cut(() -> {
                    film.land();
                    plan();
                    player.run(client -> {
                        Session.getNotebook().setActive(project);
                        Sites.choose(project, drawing);
                    });
                    run("gamemode survival @a");
                    own();
                });
                film.look(new Vec3(.5, FLOOR + 6, -10.5), 1);
                film.fly(new Vec3(6.5, FLOOR + 9.5, 4.5), 5);
                film.voice("nice");
                film.pause(.4);
                save();
                film.cut(this::beside);
                again();
                copy();
            }
        }
        film.title(true);
        film.hold(.3);
        film.voice("links");
        film.pause(1.2);
    }

    /** The second house, row by row. */
    private void copy() {
        context.getInput().pressMouse(RIGHT);
        context.waitForScreen(BuildScreen.class);
        film.cut(() -> {
            film.land();
            player.close();
            run("gamemode spectator @a");
            run("tp @a 9 " + (FLOOR + 5) + " 13 145 0");
            context.waitTicks(60);
            context.waitFor(client -> Preview.isReady());
            quiet();
            film.drone();
        });
        film.face(new Vec3(.5, FLOOR + 4.5, -2));
        film.fly(new Vec3(-5, FLOOR + 8, 15), 8);
        film.voice("share");
        for (int y = 0; y < 9; y++) for (int z = -15; z <= -7; z++) {
            run("clone -5 " + (FLOOR + y) + " " + z + " 5 " + (FLOOR + y) + " " + z + " -5 " + (FLOOR + y) + " " + (z + 11));
            film.hold(.05);
        }
        film.pause(.4);
    }

    // The scenes

    /** What somebody wants to build, before the question what it needs. */
    private void hook() {
        film.face(HEART.add(0, 1, 0));
        film.fly(new Vec3(0, FLOOR + 6, 14), 11);
        film.fadeIn(1);
        film.hold(.4);
        film.voice("hook");
        film.pause(.7);
    }

    private void name() {
        film.title(true);
        film.hold(.3);
        film.voice("name");
        film.pause(1.1);
        film.title(false);
        film.hold(.5);
    }

    private void beforeShopping() {
        empty();
        film.land();
        run("gamemode survival @a");
        // A bit of a tree, beside the player
        fill(5, 0, 1, 5, 1, 1, "oak_log");
        hotbar("stone_bricks 24", "torch 16", "bread 9", "spruce_stairs 12", "iron_axe 1");
        player.run(client -> Config.NOTE.set(Config.Note.PAPER));
        view(3.5, 1.9, 180, 0);
        quiet();
    }

    /** The list on its own, written by hand. */
    private void shopping() {
        film.face(new Vec3(1, FLOOR + 1.6, -8));
        film.fadeIn(.7);
        film.say("J", "Your shopping list");
        film.hold(.3);
        openBook();
        point(tab(BuildScreen.NOTE));
        film.click();
        film.voice("shop");
        note(it -> it.note.left, "oak log", "16", "minecraft:oak_log", () -> {}, () -> {});
        press(InputConstants.KEY_ESCAPE);
        film.say(null, "What you collect counts right away");
        film.voice("stays");
        film.look(new Vec3(5.2, FLOOR + 1.6, 1.6), 1.6);
        press(InputConstants.KEY_5);
        film.walk(3.2, 1.7);
        film.arrive();
        film.aim(new Vec3(5.1, FLOOR + 1.55, 1.6));
        chop(1);
        film.aim(new Vec3(5.1, FLOOR + .6, 1.4));
        chop(0);
        film.walk(4.7, 1.5);
        film.arrive();
        if (player.get(client -> carriedLogs() < 2)) run("tp @e[type=item] @p");
        film.until(client -> carriedLogs() == 2, 100);
        film.pause(1);
    }

    private void beforeBook() {
        // The next one is the only project, so the list shows it
        player.run(client -> {
            Session.getNotebook().remove(active());
            Session.changed();
        });
        run("kill @e[type=item]");
        run("clear @a");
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
        if (!Film.SHORT) film.voice("look");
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
        film.voice("stash", .15);
        point(legend(2));
        film.pause(.2);
        press(InputConstants.KEY_ESCAPE);
        if (Film.SHORT) {
            film.cut(this::beforeLapse);
            film.face(HEART);
            film.fly(new Vec3(-10, FLOOR + 10, 5), 9);
            film.hold(.4);
            return;
        }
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
        film.voice("layer", .15);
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
        raisedHouse();
        stare(new Vec3(9, FLOOR + 9, 3), new Vec3(.5, FLOOR + 5, -10.5));
        context.waitTicks(40);
    }

    private void save() {
        film.look(new Vec3(.5, FLOOR + 6, -10.5), 1);
        film.fly(new Vec3(6.5, FLOOR + 9.5, 4.5), 3);
        film.fadeIn(.7);
        if (!Film.SHORT) film.voice("proud");
        film.say(null, "Save your own builds");
        film.hold(.6);
        film.aim(new Vec3(.5, FLOOR + 12, -10.5));
        film.voice("save");
        film.grab();
        film.look(new Vec3(.5, FLOOR + 9, -10.5), 1);
        film.hold(1.1);
        film.settle();
        film.release();
        film.hold(.3);
        player.run(client -> check(SelectionTool.getBox().height() == 9, "Height: " + SelectionTool.getBox()));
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

    private void again() {
        film.face(middle());
        film.fadeIn(.7);
        film.voice("again");
        film.settle();
        pullInFront();
        film.look(new Vec3(.5, FLOOR + 3, -4), 1.6);
        film.pause(1);
    }

    private void beforeLapse() {
        player.run(client -> { if (SelectionTool.isActive()) SelectionTool.cancel(); });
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
        film.face(HEART);
        film.fly(new Vec3(-10, FLOOR + 10, 5), 15);
        film.say(null, "Client-side: works on any server");
        int ticks = Film.SHORT ? 110 : 230;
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
        run("tp @a 6 " + (FLOOR + 5) + " 11 160 -12");
        context.waitTicks(80);
        quiet();
        film.drone();
    }

    private void end() {
        film.face(HEART.add(0, 1, 0));
        film.fly(new Vec3(-1, FLOOR + 8, 14), 9);
        film.fadeIn(.9);
        film.hold(.8);
        film.title(true);
        film.voice("outro");
        film.pause(.1);
        film.voice("links");
        film.pause(2.4);
    }
}
