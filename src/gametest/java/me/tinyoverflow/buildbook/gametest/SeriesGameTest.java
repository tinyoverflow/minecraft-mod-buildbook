package me.tinyoverflow.buildbook.gametest;

import static me.tinyoverflow.buildbook.gametest.Player.active;
import static me.tinyoverflow.buildbook.gametest.Player.check;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import me.tinyoverflow.bookbinder.api.Area;
import me.tinyoverflow.bookbinder.api.BookbinderScreen;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.bookbinder.api.selection.Placement;
import me.tinyoverflow.bookbinder.api.widget.BookOverlay;
import me.tinyoverflow.bookbinder.api.widget.BookWidget;
import me.tinyoverflow.bookbinder.api.widget.ChoiceRow;
import me.tinyoverflow.bookbinder.api.widget.EntryView;
import me.tinyoverflow.bookbinder.api.widget.TreeView;
import me.tinyoverflow.bookbinder.internal.ToastOverlay;
import me.tinyoverflow.bookbinder.internal.selection.SelectionTool;
import me.tinyoverflow.buildbook.Progress;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.book.SchematicTree;
import me.tinyoverflow.buildbook.book.SchematicView;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.preview.Marks;
import me.tinyoverflow.buildbook.preview.Preview;
import me.tinyoverflow.buildbook.settings.Config;
import me.tinyoverflow.buildbook.site.Sites;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;

/** Plays one part of the tutorial and records it to the file in VIDEO. EPISODE says which one. Needs Stashbook. */
public final class SeriesGameTest extends FilmGameTest {
    private static final BlockBox MILL_BOX = new BlockBox(-7, FLOOR, -17, 7, FLOOR + 17, -7);
    /** Where the title does not cover the mill. */
    private static final String FOLDER = "My builds";

    private Project project;

    @Override
    public void runTest(ClientGameTestContext context) {
        switch (System.getenv().getOrDefault("EPISODE", "1")) {
            case "1" -> play(context, this::beforeList, this::list);
            case "2" -> play(context, this::beforePlacing, this::placing);
            case "3" -> play(context, this::beforeBuilding, this::building);
            case "4" -> play(context, this::beforeSaving, this::saving);
            case "5" -> play(context, this::beforeFinding, this::finding);
            default -> throw new IllegalArgumentException("There is no such part");
        }
    }

    // 1: Your first list

    private void beforeList() {
        chest = List.of("2 oak_log 10", "4 bread 12", "6 stone_bricks 20", "10 oak_planks 24", "13 coal 31", "15 lantern 2", "21 string 7");
        storage();
        lakeHouse();
        shaders();
        shot(-3, 3.5, 6, 195, -10);
    }

    private void list() {
        film.face(new Vec3(.5, FLOOR + 5, -10));
        film.fly(new Vec3(4, FLOOR + 4, 5), 9);
        opening("Part 1: Your first list");
        film.pause(.2);
        film.cut(() -> {
            clear();
            // A bit of a tree, beside the player
            fill(5, 0, 1, 5, 1, 1, "oak_log");
            hotbar("stone_bricks 24", "oak_planks 12", "bread 9", "torch 16", "iron_axe 1");
            ground(3.5, 1.9, 180, 0);
        });
        film.look(new Vec3(1, FLOOR + 1.6, -8), 2);
        film.fadeIn(.7);
        film.say("J", "Open the book");
        film.voice("book");
        film.cue(.5);
        openBook();
        film.cue(2.2);
        point(tab(BuildScreen.PROJECTS));
        film.click();
        film.say(null, "Create a project");
        film.cue(3.2);
        point(player.area(player.widget(it -> it.projects.left, "create")));
        film.click();
        // It has the focus already, but the tooltip of the button would be in the way
        point(player.area(player.widget(it -> it.projects.right, "name")));
        film.cue(6.1);
        film.type("Lake house");
        film.pause(.4);
        film.say(null, "Write down what you need");
        film.voice("add");
        film.cue(.9);
        note(it -> it.projects.right, "oak log", "16", "minecraft:oak_log", () -> film.cue(3.4), () -> film.voice("many"));
        press(InputConstants.KEY_ESCAPE);
        film.voice("pin");
        // The first project is on the note from the start
        player.run(client -> check(active().getName().equals("Lake house") && Session.getNotebook().isPinned(), "Not on the note: " + active().getName()));
        film.pause(1);

        film.say("J", "Also works in your inventory");
        film.voice("point");
        film.cue(1);
        press(InputConstants.KEY_E);
        film.until(client -> client.gui.screen() instanceof InventoryScreen, 40);
        film.cue(3);
        slot(166, 142, 0, 0);
        film.cue(4.5);
        press(InputConstants.KEY_J);
        player.run(client -> check(active().find("minecraft:stone_bricks").orElseThrow().getGoal() == 64, "No bricks on the list"));
        film.pause(1);
        press(InputConstants.KEY_ESCAPE);

        film.say(null, "What you collect counts right away");
        film.look(new Vec3(5.2, FLOOR + 1.6, 1.6));
        film.hold(.3);
        press(InputConstants.KEY_5);
        film.walk(3.2, 1.7);
        film.arrive();
        film.aim(new Vec3(5.1, FLOOR + 1.55, 1.6));
        film.voice("counts");
        chop(1);
        film.aim(new Vec3(5.1, FLOOR + .6, 1.4));
        chop(0);
        film.look(new Vec3(5.9, FLOOR + .4, 1.4), 1);
        film.cue(2.2);
        film.walk(4.7, 1.5);
        film.arrive();
        // It may have jumped too far away
        if (player.get(client -> carriedLogs() < 2)) run("tp @e[type=item] @p");
        film.until(client -> carriedLogs() == 2, 100);
        film.look(new Vec3(.5, FLOOR + 1.6, -8), 2.8);
        film.pause(.9);

        film.say(null, "Mark your building site");
        film.voice("site");
        film.cue(.4);
        openBook();
        film.cue(1.6);
        point(tab(BuildScreen.PROJECTS));
        film.click();
        var site = player.widget(it -> it.projects.right, "site");
        film.cue(4.2);
        point(player.area(site));
        film.click();
        choice(site, 1);
        film.until(client -> SelectionTool.isFlying(), 40);
        film.look(new Vec3(-2, FLOOR + 1.5, -8), 2);
        film.fly(new Vec3(-2.5, FLOOR + 5, -.5), 2.6);
        film.hold(1.4);
        film.say(null, "Click two corners, then the height");
        film.aim(new Vec3(-3.5, FLOOR, -7.5));
        film.hold(.7);
        film.voice("corner");
        click();
        film.hold(.4);
        film.voice("other");
        film.fly(new Vec3(-1, FLOOR + 6, -1.5), 2);
        film.aim(new Vec3(4.5, FLOOR, -13.5));
        film.hold(.2);
        click();
        film.say(null, null);
        film.voice("high");
        film.look(new Vec3(4.5, FLOOR + 4, -13.5), 1.4);
        film.settle();
        film.hold(.2);
        click();
        film.pause(.4);
        player.run(client -> check(SelectionTool.getBox().equals(new BlockBox(-4, FLOOR - 1, -14, 4, FLOOR + 3, -8)), "Marked: " + SelectionTool.getBox()));
        context.getInput().pressMouse(RIGHT);
        context.waitForScreen(BuildScreen.class);
        film.land();
        film.hold(.7);
        press(InputConstants.KEY_ESCAPE);

        film.say(null, "Blocks inside count as built");
        film.look(new Vec3(-.5, FLOOR, -7.5), 1.8);
        film.walk(1, -4.6, .12);
        press(InputConstants.KEY_1);
        film.arrive();
        film.voice("placed");
        for (int x = -2; x <= 3; x++) lay(new Vec3(x + .5, FLOOR, -7.3), new BlockPos(x, FLOOR, -8));
        film.look(new Vec3(.5, FLOOR + 1.4, -8), 1.4);
        film.pause(1.2);
        player.run(client -> check(built("minecraft:stone_bricks") == 6, "Built: " + built("minecraft:stone_bricks")));

        // Only now there is something of every color
        film.say("J", "What the colors mean");
        film.voice("bars");
        film.cue(.2);
        openBook();
        point(tab(BuildScreen.NOTE));
        film.click();
        int bricks = player.get(client -> active().getMaterials().indexOf(active().find("minecraft:stone_bricks").orElseThrow()));
        point(player.entry(it -> it.note.left, "list", bricks));
        film.click();
        double[] when = {2.6, 3.6, 5.3, 7.1};
        for (int i = 0; i < when.length; i++) {
            film.cue(when[i]);
            point(legend(i));
        }
        film.pause(.6);
        film.say(null, null);
        press(InputConstants.KEY_ESCAPE);
        film.hold(.5);

        film.cut(() -> {
            lakeHouse();
            run("time set 12300");
            shot(5, 3.5, 5, 160, -8);
        });
        film.face(new Vec3(.5, FLOOR + 5, -10));
        film.fly(new Vec3(-2, FLOOR + 5, 8), 11);
        ending();
    }

    private void lakeHouse() {
        clear();
        house();
        set(-1, 1, -7, "wall_torch[facing=south]");
    }

    private static long built(String item) { return Progress.of(active(), active().find(item).orElseThrow()).built(); }

    // 2: Placing a schematic

    private void beforePlacing() {
        files();
        put(Windmill.blocks(), MIDDLE, Rotation.NONE);
        shaders();
        shot(6, 4, 9, 150, -12);
    }

    private void placing() {
        film.face(HEART.add(0, 1, 0));
        film.fly(new Vec3(-2, FLOOR + 5, 9), 9);
        opening("Part 2: Placing a schematic");
        film.pause(.2);
        film.cut(() -> {
            clear();
            hotbar("stone_bricks 40", "calcite 24", "spruce_planks 16", "stone_brick_stairs 3", "iron_axe 1");
            ground(4.5, .5, 180, -3);
        });
        // Straight ahead, because the mill appears in front of the player
        film.look(new Vec3(4.5, FLOOR + 3, -11.5), 2);
        film.fadeIn(.7);
        film.say(null, "Drop in a .litematic, .schem or .nbt");
        film.voice("drag");
        film.cue(.2);
        openBook();
        film.cue(.8);
        point(tab(BuildScreen.SCHEMATICS));
        film.click();
        double[] size = player.get(client -> new double[] {client.getWindow().getWidth(), client.getWindow().getHeight()});
        film.point(size[0] - 4, size[1] * .3);
        film.carry(MILL);
        var rows = player.area(player.widget(it -> it.schematics.left, "list"));
        point(new Area(rows.x() + 20, rows.y() + 50, 40, 20));
        film.hold(.15);
        film.carry(null);
        player.run(client -> client.mouseHandler.onDrop(client.getWindow().handle(), List.of(desktop.resolve(MILL).toString())));
        film.until(client -> selected(MILL), 60);
        film.cue(4.6);
        point(player.area(player.widget(it -> it.schematics.left, "add")));
        var view = (SchematicView) player.widget(it -> it.schematics.right, "view");
        film.until(client -> view.isReady(), 200);
        film.pause(.2);

        // As long as the lanterns at the door are in front
        film.say(null, "By day or by night");
        point(player.get(client -> view.getLightArea()));
        film.click();
        film.hold(2.2);
        film.click();
        film.hold(.4);

        film.say(null, "Look at it from every side");
        var area = player.area(view);
        point(new Area(area.x() + area.w() / 2 + 28, area.y() + area.h() / 2, 10, 10));
        film.voice("turn");
        film.grab();
        point(new Area(area.x() + area.w() - 14, area.y() + area.h() / 2 + 6, 10, 10));
        // Ends with the sails at the front
        point(new Area(area.x() + 14, area.y() + area.h() / 2 - 6, 10, 10));
        film.release();
        film.hold(.1);
        point(new Area(area.x() + area.w() - 34, area.y() + area.h() + 8, 24, 8));
        film.cue(2.3);
        film.say(null, "All materials you need");
        var all = player.widget(it -> it.schematics.right, "all");
        point(player.area(all));
        film.click();
        var sheet = player.get(client -> all.getOverlay());
        film.until(client -> sheet.acceptsClick(true), 40);
        film.pause(1.2);
        press(InputConstants.KEY_ESCAPE);
        film.until(client -> !sheet.isShowing(), 40);
        film.say(null, null);
        film.voice("place");
        point(player.area(player.widget(it -> it.schematics.right, "place")));
        film.cue(1.2);
        film.click();
        film.until(client -> SelectionTool.isActive() && client.gui.screen() == null, 60);
        film.say(null, null);
        film.until(client -> Preview.isReady(), 200);
        player.run(client -> check(SelectionTool.getBox().equals(new BlockBox(-1, FLOOR, -19, 9, FLOOR + 17, -5)), "It starts at " + SelectionTool.getBox()));

        // Time to see where it went
        film.pause(1);
        film.voice("arrows");
        film.look(HEART.add(4, 0, 0), 1.6);
        film.fly(new Vec3(2.5, FLOOR + 13, 8.5), 2.6);
        film.cue(2.8);
        film.settle();
        var west = arrow(-1);
        film.look(west, .7);
        film.settle();
        film.hold(.15);
        film.grab();
        film.look(west.subtract(2, 0, 0), 1.2);
        film.settle();
        film.hold(.1);
        film.release();
        film.pause(.2);
        player.run(client -> check(SelectionTool.getBox().equals(new BlockBox(-3, FLOOR, -19, 7, FLOOR + 17, -5)), "It is at " + SelectionTool.getBox()));

        film.voice("ring");
        film.look(middle().add(0, 0, 22 / 16.0 * size()), .6);
        film.settle();
        film.cue(.9);
        click();
        film.hold(1.1);
        player.run(client -> check(SelectionTool.getPlacement().turns() == 1, "Not turned: " + SelectionTool.getPlacement()));

        film.voice("handles");
        film.fly(new Vec3(4.5, FLOOR + 19, 7.5), 2);
        var top = middle().add(0, 9, 0);
        film.look(top, 1.3);
        film.settle();
        film.hold(.1);
        film.grab();
        film.look(top.subtract(0, 8, 0), 1.2);
        film.hold(1.6);
        player.run(client -> check(SelectionTool.getBox().height() < 13, "Not cut: " + SelectionTool.getBox()));
        film.look(top.add(0, 1.4, 0), 1.1);
        film.hold(1.1);
        film.settle();
        film.release();
        film.pause(.2);
        player.run(client -> check(SelectionTool.getBox().equals(SelectionTool.getPlacement().limit()), "Still cut: " + SelectionTool.getPlacement()));

        film.voice("wheel");
        film.fly(new Vec3(2.5, FLOOR + 12, 8.5), 1.8);
        film.look(middle(), 1.4);
        film.settle();
        film.look(arrow(-1), .6);
        film.settle();
        film.say(null, "Mouse wheel: one block at a time");
        film.cue(3.1);
        context.getInput().scroll(1);
        film.hold(.9);
        context.getInput().scroll(1);
        film.pause(.4);
        player.run(client -> check(SelectionTool.getBox().equals(MILL_BOX), "Placed at " + SelectionTool.getBox()));

        film.voice("fits");
        film.look(HEART.add(0, 1, 0), 1.2);
        film.cue(1.4);
        context.getInput().pressMouse(RIGHT);
        context.waitForScreen(BuildScreen.class);
        film.land();
        project = player.get(client -> active());
        check(player.get(client -> project.getSite() instanceof Site.Plan), "Another project is active: " + project.getName());
        film.cue(2.2);
        press(InputConstants.KEY_ESCAPE);
        film.look(new Vec3(.5, FLOOR + 7, -11.5), 1.6);
        film.pause(1);

        film.say("J", "The list writes itself");
        openBook();
        film.voice("list");
        point(tab(BuildScreen.NOTE));
        film.click();
        film.cue(1.2);
        point(player.entry(it -> it.note.left, "list", 2));
        film.click();
        film.pause(.3);

        film.say(null, "Move it again at any time");
        film.voice("again");
        film.cue(1);
        point(tab(BuildScreen.PROJECTS));
        film.click();
        var site = player.widget(it -> it.projects.right, "site");
        point(player.area(site));
        film.click();
        choice(site, 2);
        film.until(client -> SelectionTool.isActive() && client.gui.screen() == null, 60);
        film.say(null, null);
        film.look(HEART, 1.6);
        film.fly(new Vec3(2.5, FLOOR + 12, 8.5), 1.8);
        film.hold(2.2);
        film.settle();
        film.look(arrow(-1), .7);
        film.settle();
        for (int i = 0; i < 3; i++) {
            context.getInput().scroll(1);
            film.hold(.35);
        }
        film.pause(.4);
        context.getInput().pressMouse(RIGHT);
        context.waitForScreen(BuildScreen.class);
        film.land();
        player.run(client -> check(((Site.Plan) project.getSite()).getDrawing().placement().box().minX() == MILL_BOX.minX() - 3, "Not moved: " + project.getSite()));
        film.hold(.5);

        film.cut(() -> {
            player.close();
            var turned = player.get(client -> ((Site.Plan) project.getSite()).getDrawing().placement().moved(3, 0, 0));
            player.run(client -> Sites.choose(project, new Site.Drawing(MILL, turned)));
            shot(6, 5, 11, 150, -10);
            context.waitFor(client -> Preview.isReady());
        });
        film.face(HEART.add(0, 1, 0));
        film.fly(new Vec3(-3, FLOOR + 7, 14), 9);
        ending();
    }

    // 3: Building it

    private void beforeBuilding() {
        mill();
        shaders();
        shot(-6, 4, 9, 205, -12);
        context.waitFor(client -> Preview.isReady());
    }

    private void building() {
        film.face(HEART.add(0, 1, 0));
        film.fly(new Vec3(3, FLOOR + 5, 9), 9);
        opening("Part 3: Building it");
        film.pause(.2);
        film.cut(() -> {
            var all = Windmill.blocks();
            all.keySet().removeIf(it -> it.getY() > 1 && !(it.getX() == 0 && it.getZ() == 4 && it.getY() == 2) || it.getY() == 1 && it.getZ() == 4 && it.getX() != 0 || it.equals(new BlockPos(1, 0, Windmill.FRONT)));
            put(all, MIDDLE, Rotation.NONE);
            hotbar("stone_bricks 24", "stone_brick_stairs 3", "netherite_pickaxe[enchantments={\"minecraft:efficiency\":5}]");
            run("effect give @a minecraft:haste infinite 3 true");
            ground(-1.5, -1.2, 190, 5);
            player.press(InputConstants.KEY_1);
        });
        film.look(new Vec3(-.6, FLOOR + 2.6, -8), 1.5);
        film.fadeIn(.7);
        film.say(null, "Translucent means missing");
        film.voice("shine");
        film.walk(-.4, -4.2, .06);
        film.cue(2.4);
        film.arrive();
        brick(-2);
        brick(-1);
        film.pause(.2);
        film.say(null, "Your hotbar comes first");
        film.voice("note");
        film.walk(.9, -4.2, .07);
        brick(1);
        brick(2);
        film.look(new Vec3(.8, FLOOR + 1.6, -8), 1.2);
        film.pause(.4);
        player.run(client -> check(built("minecraft:stone_bricks") >= 80, "Built: " + built("minecraft:stone_bricks")));

        // From the side, so it gets the wrong way round
        film.look(new Vec3(1.6, FLOOR + .3, -6.5), 1.4);
        film.walk(4.1, -6.1, .1);
        press(InputConstants.KEY_2);
        film.arrive();
        var step = new BlockPos(1, FLOOR, -7);
        lay(new Vec3(1.6, FLOOR, -6.5), step);
        player.run(client -> check(!client.level.getBlockState(step).equals(Windmill.blocks().get(new BlockPos(1, 0, 5))), "It is the right way round"));
        film.hold(.3);
        film.say(null, "Wrong blocks turn red");
        film.voice("oops");
        film.look(new Vec3(1.5, FLOOR + .5, -6.5), 1);
        film.walk(3, -3.4, .1);
        film.pause(.1);
        film.voice("sign");
        film.walk(1.2, -3.4, .1);
        film.arrive();
        film.settle();
        film.pause(.4);
        player.run(client -> check(Marks.getLooked() != null, "No sign"));
        film.voice("fixed");
        press(InputConstants.KEY_3);
        film.cue(.3);
        context.getInput().holdKey(options -> options.keyAttack);
        film.until(client -> client.level.getBlockState(step).isAir(), 60);
        context.getInput().releaseKey(options -> options.keyAttack);
        press(InputConstants.KEY_2);
        film.cue(1.6);
        lay(new Vec3(1.5, FLOOR, -6.4), step);
        player.run(client -> check(client.level.getBlockState(step).equals(Windmill.blocks().get(new BlockPos(1, 0, 5))), "The step is " + client.level.getBlockState(step)));
        film.pause(.5);

        film.say(null, "Only the lowest layers");
        film.voice("slider");
        film.look(new Vec3(.6, FLOOR + 6, -10), 1.8);
        film.walk(.5, 2.4, .13);
        film.cue(2.3);
        film.arrive();
        openBook();
        point(tab(BuildScreen.PROJECTS));
        film.click();
        height(1, 1 / 6.0);
        film.cue(5.1);
        press(InputConstants.KEY_ESCAPE);
        film.look(new Vec3(.6, FLOOR + 3, -10), 1);
        film.pause(.8);
        player.run(client -> check(plan().getHeight() < 8, "Layers: " + plan().getHeight()));

        film.say(null, "Or layer by layer");
        openBook();
        point(tab(BuildScreen.PROJECTS));
        film.click();
        height(1 / 6.0, 1);
        film.voice("steps");
        point(player.get(client -> ((BookbinderScreen) client.gui.screen()).getSettingsTabArea()));
        film.click();
        film.hold(.3);
        point(player.get(client -> category(3)));
        film.click();
        film.hold(.2);
        var row = player.get(client -> setting("Layers"));
        point(player.area(row));
        film.click();
        var sheet = player.get(client -> row.getOverlay());
        film.until(client -> sheet.acceptsClick(true), 40);
        film.cue(4.1);
        var fields = player.get(client -> sheet.getArea());
        point(new Area(fields.x(), fields.y() + 20, fields.w(), 20));
        film.click();
        film.pause(.5);
        player.run(client -> check(Config.GHOST_LAYERS.get() == Config.Layer.CURRENT && plan().getHeight() >= MILL_BOX.height(), Config.GHOST_LAYERS.get() + " " + plan().getHeight()));
        for (int i = 0; i < 3 && player.get(client -> client.gui.screen() != null); i++) {
            press(InputConstants.KEY_ESCAPE);
            film.hold(.2);
        }
        film.hold(.8);

        film.cut(() -> {
            var all = Windmill.blocks();
            all.keySet().removeIf(it -> it.getY() > 2 || it.getY() == 2 && it.getZ() == 4 && Math.abs(it.getX()) == 1);
            put(all, MIDDLE, Rotation.NONE);
            hotbar("calcite 24");
            ground(.5, -3.4, 180, -8);
            player.press(InputConstants.KEY_1);
        });
        film.look(new Vec3(.5, FLOOR + 2.8, -8), 1);
        film.walk(.5, -4.4, .04);
        film.fadeIn(.7);
        film.arrive();
        lay(new Vec3(2, FLOOR + 2.5, -7.4), new BlockPos(1, FLOOR + 2, -8));
        film.voice("next");
        film.look(new Vec3(-1, FLOOR + 2.5, -7.4), .8);
        film.cue(.9);
        lay(new Vec3(-1, FLOOR + 2.5, -7.4), new BlockPos(-1, FLOOR + 2, -8));
        film.look(new Vec3(.5, FLOOR + 3.4, -8), 1);
        film.walk(.5, -2.6, .08);
        film.pause(1);

        film.cut(() -> {
            // Every message about a material would be one too many
            player.run(client -> Session.getNotebook().setPinned(false));
            run("time set 6000");
            shot(9, 4, 5, 150, -10);
        });
        done();
        film.cut(() -> {
            run("time set 12300");
            shot(6, 5, 11, 160, -12);
        });
        film.face(HEART.add(0, 1, 0));
        film.fly(new Vec3(-1, FLOOR + 8, 14), 9);
        ending();
    }

    /** The rest of the mill, block by block. */
    private void done() {
        var all = Windmill.blocks();
        var rest = Windmill.order(all).stream().filter(it -> it.getY() > 2).toList();
        film.face(HEART);
        film.fly(new Vec3(1, FLOOR + 9, 9), 10);
        film.say(null, null);
        film.fadeIn(.7);
        int ticks = 90;
        for (int i = 0; i < ticks; i++) {
            var part = rest.subList(rest.size() * i / ticks, rest.size() * (i + 1) / ticks);
            game.getServer().runOnServer(server -> {
                for (BlockPos pos : part) server.overworld().setBlock(MIDDLE.offset(pos), all.get(pos), flags(all.get(pos)));
            });
            if (i == ticks - 44) film.voice("done");
            film.hold(.05);
        }
        film.until(client -> ToastOverlay.get().visible().stream().anyMatch(it -> it.content().toast().getId().startsWith("built")), 60);
        film.pause(1.6);
    }

    private Site.Plan plan() { return (Site.Plan) project.getSite(); }

    /** Pulls the slider for the layers, 1 is the right end. */
    private void height(double from, double to) {
        var row = player.area(player.widget(it -> it.projects.right, "height"));
        // The knob stays inside
        point(new Area((int) (row.x() + 6 + (row.w() - 12) * from) - 4, row.y() + 14, 8, 8));
        film.grab();
        point(new Area((int) (row.x() + 6 + (row.w() - 12) * to) - (to < 1 ? 4 : 0), row.y() + 14, 8, 8));
        film.release();
        film.hold(.3);
    }

    private static List<BookWidget> widgets(boolean right) {
        var open = ((BookbinderScreen) net.minecraft.client.Minecraft.getInstance().gui.screen()).getTab();
        return Player.tree((right ? open.right() : open.left()).widgets());
    }

    @SuppressWarnings("unchecked")
    private static Area category(int index) {
        var list = (EntryView<Object>) widgets(false).stream().filter(it -> it instanceof EntryView).findFirst().orElseThrow();
        return list.getEntryArea(list.getEntries().get(index));
    }

    private static BookWidget setting(String title) {
        return widgets(true).stream().filter(it -> it instanceof ChoiceRow<?> row && row.getTitle().getString().equals(title)).findFirst().orElseThrow();
    }

    // 4: Saving your own builds

    private void beforeSaving() {
        files();
        clear();
        raisedHouse();
        shaders();
        shot(5, 3.5, 5, 160, -8);
    }

    private void saving() {
        film.face(new Vec3(.5, FLOOR + 5, -10));
        film.fly(new Vec3(-3, FLOOR + 4, 6), 11);
        opening("Part 4: Saving your own builds");
        film.pause(.2);
        film.cut(() -> ground(8.5, 7.5, 180, 0));
        film.look(new Vec3(7.5, FLOOR + 2.5, -10), 1.5);
        film.fadeIn(.7);
        film.say(null, "Save what you have built");
        film.voice("disk");
        film.cue(.2);
        openBook();
        film.cue(.9);
        point(tab(BuildScreen.SCHEMATICS));
        film.click();
        point(player.area(player.widget(it -> it.schematics.left, "save")));
        film.cue(3);
        film.click();
        film.until(client -> SelectionTool.isFlying(), 40);
        film.voice("corner");
        film.look(new Vec3(-2, FLOOR + 1.5, -7), 1.8);
        film.fly(new Vec3(-4, FLOOR + 4.5, .5), 2.6);
        film.say(null, "Click two corners, then the height");
        film.hold(1.8);
        film.aim(new Vec3(-4.5, FLOOR + 1, -6.5));
        film.hold(.6);
        click();
        film.voice("other");
        film.fly(new Vec3(10.5, FLOOR + 4, -6.5), 3.8);
        film.look(new Vec3(5.5, FLOOR + 1, -14.5), 3.8);
        film.settle();
        film.hold(.2);
        click();
        film.say(null, null);
        film.voice("high");
        film.look(new Vec3(5.5, FLOOR + 12, -14.5), 1.8);
        film.settle();
        film.hold(.2);
        click();
        film.pause(.2);
        player.run(client -> check(SelectionTool.getBox().equals(new BlockBox(-5, FLOOR, -15, 5, FLOOR + 11, -7)), "Marked: " + SelectionTool.getBox()));
        film.voice("pull");
        film.fly(new Vec3(6.5, FLOOR + 9.5, 4.5), 2.2);
        film.look(new Vec3(.5, FLOOR + 12, -10.5), 1.6);
        film.hold(1.2);
        film.settle();
        film.hold(.1);
        film.grab();
        film.look(new Vec3(.5, FLOOR + 9, -10.5), 1);
        film.hold(1.1);
        film.settle();
        film.release();
        film.pause(.3);
        player.run(client -> check(SelectionTool.getBox().height() == 9, "Height: " + SelectionTool.getBox()));

        film.voice("name");
        film.cue(.3);
        context.getInput().pressMouse(RIGHT);
        context.waitForScreen(BuildScreen.class);
        film.land();
        var button = player.widget(it -> it.schematics.left, "save");
        film.until(client -> button.getOverlay().acceptsClick(true), 60);
        film.type("Lake house");
        film.hold(.2);
        press(InputConstants.KEY_RETURN);
        film.until(client -> selected(HOUSE), 100);
        film.pause(1);

        film.say(null, "Folders keep them tidy");
        film.voice("folder");
        film.cue(.5);
        point(player.area(player.widget(it -> it.schematics.left, "create")));
        film.click();
        film.hold(.3);
        press(InputConstants.KEY_END);
        for (int i = 0; i < "New folder".length(); i++) {
            context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
            film.hold(.035);
        }
        film.type(FOLDER);
        film.hold(.2);
        press(InputConstants.KEY_RETURN);
        film.until(client -> selected(FOLDER), 40);
        film.hold(.3);
        point(node(HOUSE));
        film.grab();
        film.hold(.1);
        point(node(FOLDER));
        film.hold(.2);
        film.release();
        film.until(client -> selected(FOLDER + "/" + HOUSE), 60);
        film.pause(.6);

        film.say(null, "Place it again");
        film.voice("again");
        point(player.area(player.widget(it -> it.schematics.right, "place")));
        film.click();
        film.until(client -> SelectionTool.isActive() && client.gui.screen() == null && Preview.isReady(), 200);
        film.look(middle(), 1.8);
        film.fly(new Vec3(6, FLOOR + 11, 15), 2.4);
        film.hold(2);
        film.settle();
        pullInFront();
        film.pause(.7);
        context.getInput().pressMouse(RIGHT);
        context.waitForScreen(BuildScreen.class);
        film.land();

        film.say(null, "Works with Litematica and WorldEdit");
        film.voice("share");
        film.cue(.1);
        point(tab(BuildScreen.SCHEMATICS));
        film.click();
        point(node(FOLDER + "/" + HOUSE));
        film.cue(2.7);
        point(player.area(player.widget(it -> it.schematics.left, "open")));
        film.pause(.6);

        film.cut(() -> {
            player.close();
            player.run(client -> Sites.clear(active()));
            run("clone -5 " + FLOOR + " -15 5 " + (FLOOR + 8) + " -7 -5 " + FLOOR + " -4");
            run("time set 12300");
            shot(-8, 5, 13, 210, 0);
        });
        film.face(new Vec3(.5, FLOOR + 5, -4));
        film.fly(new Vec3(-3, FLOOR + 6.5, 15), 10);
        ending();
    }

    private static boolean selected(String path) {
        return net.minecraft.client.Minecraft.getInstance().gui.screen() instanceof BuildScreen book && book.schematics.getSelected() != null && book.schematics.getSelected().path().equals(path);
    }

    @SuppressWarnings("unchecked")
    private Area node(String path) {
        var tree = (TreeView<SchematicTree.Node>) player.widget(it -> it.schematics.left, "list");
        return player.get(client -> tree.getEntryArea(tree.getEntries().stream().filter(it -> it.getPath().equals(path)).findFirst().orElseThrow()));
    }

    // 5: Finding your blocks

    /** What is in the chests, from the front to the back, first the lower ones. */
    private static final List<String> CHESTS = List.of(
        "1 bread 12,4 calcite 64,12 white_wool 48,16 coal 31,22 string 9", "3 cobblestone 64,4 cobblestone 64,13 dirt 40", "2 stone_bricks 64,11 spruce_log 24,15 bone 8",
        "2 calcite 40,6 wheat 20,13 candle 2,20 leather 11", "5 sand 64,6 gravel 30", "3 feather 14,10 glass 20,14 apple 6,24 spruce_fence 18",
        "4 oak_sapling 12,14 beef 9", "7 mangrove_stairs 48,12 paper 20", "3 iron_ingot 17,15 copper_ingot 40", "2 redstone 33,13 rail 60", "8 spruce_planks 64,17 flint 4", "5 clay_ball 25");
    /** The one that gets its bookmark in the film, and the one that never does. */
    private static final int MARKED = 3, UNKNOWN = 5;

    private static BlockPos chestAt(int index) { return new BlockPos(-6, FLOOR + index / 6, -4 + index % 6); }

    private void beforeFinding() {
        for (int i = 0; i < CHESTS.size(); i++) {
            var pos = chestAt(i);
            var items = List.of(CHESTS.get(i).split(",")).stream().map(it -> it.split(" ")).map(it -> "{Slot:" + it[0] + "b,id:\"minecraft:" + it[1] + "\",count:" + it[2] + "}").toList();
            set(pos.getX(), pos.getY() - FLOOR, pos.getZ(), "chest[facing=east]{Items:[" + String.join(",", items) + "]}");
        }
        for (int z : new int[] {-5, 2}) {
            fill(-6, 0, z, -6, 1, z, "spruce_log");
            set(-6, 2, z, "lantern");
        }
        for (int i = 0; i < CHESTS.size(); i++) {
            if (i == MARKED || i == UNKNOWN) continue;
            var pos = chestAt(i);
            run("tp @a -3.5 " + FLOOR + " " + (pos.getZ() + .5) + " 90 10");
            context.waitTicks(15);
            openContainer(pos);
            player.run(client -> {
                me.tinyoverflow.stashbook.client.Settings.INSTANCE.setToastContainers(false);
                var watch = me.tinyoverflow.stashbook.client.ContainerWatch.INSTANCE;
                watch.toggle(watch.getActive());
            });
            context.waitTicks(3);
            player.close();
        }
        mill();
        var some = Windmill.blocks();
        some.keySet().removeIf(it -> it.getY() > 2);
        put(some, MIDDLE, Rotation.NONE);
        shaders();
        shot(-.5, 1.6, 3.5, 100, 0);
    }

    private void finding() {
        film.face(new Vec3(-6, FLOOR + 1.6, -1));
        film.fly(new Vec3(-.8, FLOOR + 1.4, -4), 15);
        opening("Part 5: Finding your blocks");
        film.say(null, "Stashbook remembers your chests");
        film.look(new Vec3(-5.5, FLOOR + 1.2, -1.5), 3);
        film.voice("stash");
        film.pause(.2);
        film.cut(() -> {
            run("clear @a");
            ground(-2.6, .4, 110, 10);
        });
        film.look(front(MARKED), 1.4);
        film.walk(-3.4, -.6, .06);
        film.fadeIn(.7);
        film.voice("mark");
        film.arrive();
        openChest(MARKED);
        film.say(null, "Click the bookmark");
        double[] half = player.get(client -> new double[] {client.getWindow().getGuiScaledWidth() / 2.0, client.getWindow().getGuiScaledHeight() / 2.0, client.getWindow().getGuiScale()});
        film.point((half[0] + 88 + 12) * half[2], (half[1] - 84 + 28) * half[2]);
        film.click();
        film.pause(.7);
        player.run(client -> check(me.tinyoverflow.stashbook.client.ContainerWatch.INSTANCE.getActive().getTracked(), "No bookmark"));
        press(InputConstants.KEY_ESCAPE);

        film.say("J", "Gold: already in your storage");
        film.look(new Vec3(-5.5, FLOOR + 1.2, -1.2), 1.6);
        film.voice("gold");
        film.cue(.3);
        openBook();
        point(tab(BuildScreen.NOTE));
        film.click();
        // The logs, some of them are built and some are in a chest
        point(player.entry(it -> it.note.left, "list", 1));
        film.cue(4.2);
        film.click();
        var containers = player.area(player.widget(it -> it.note.right, "containers"));
        film.cue(5);
        point(new Area(containers.x() + 20, containers.y() + 26, 50, 10));
        film.cue(6.4);
        point(new Area(containers.x() + containers.w() - 40, containers.y() + 26, 24, 10));
        film.pause(.5);
        press(InputConstants.KEY_ESCAPE);

        film.say("H", "Light up the right chests");
        film.voice("glow");
        film.look(new Vec3(-5.5, FLOOR + 1.2, -1.2), 1.5);
        film.walk(-1.4, -1, .06);
        film.cue(2.5);
        press(InputConstants.KEY_H);
        film.pause(.8);
        player.run(client -> check(me.tinyoverflow.buildbook.Fetching.isActive(), "Nothing lights up"));

        film.say(null, "The right items are marked");
        film.look(front(0), 1.4);
        film.walk(-3.4, -3.1, .1);
        film.voice("grab");
        film.arrive();
        openChest(0);
        film.cue(2.2);
        take(4, 0);
        take(3, 1);
        film.pause(.5);
        press(InputConstants.KEY_ESCAPE);
        player.run(client -> check(Progress.of(project, project.find("minecraft:calcite").orElseThrow()).carried() == 61, "No calcite in the inventory"));

        film.say(null, null);
        film.voice("less");
        film.look(new Vec3(-2.5, FLOOR + 1.6, -8), 2.4);
        film.walk(-2.4, -1.4, .07);
        film.pause(.3);
        film.look(new Vec3(-5.5, FLOOR + 1.2, -.6), 2.4);
        film.hold(1);
        film.say("H", "And back to normal");
        film.voice("off");
        film.cue(.4);
        press(InputConstants.KEY_H);
        film.walk(-3.3, 1.2, .08);
        film.pause(.2);

        film.say("H", "Without Stashbook: open the chest");
        film.voice("alone");
        film.look(front(UNKNOWN), 1.2);
        film.arrive();
        film.cue(1.9);
        press(InputConstants.KEY_H);
        openChest(UNKNOWN);
        film.pause(1.6);
        press(InputConstants.KEY_ESCAPE);

        film.cut(() -> {
            put(Windmill.blocks(), MIDDLE, Rotation.NONE);
            run("time set 12300");
            shot(5, 5, 11, 165, -12);
        });
        film.face(HEART.add(0, 1, 0));
        film.fly(new Vec3(-1, FLOOR + 8, 14), 9);
        ending();
    }

    /** Shift does not reach the clicks of a test, so the click itself says what it means. */
    private void take(int column, int row) {
        slot(168, 18, column, row);
        film.hold(.15);
        player.run(client -> client.gameMode.handleContainerInput(client.player.containerMenu.containerId, column + 9 * row, 0, ContainerInput.QUICK_MOVE, client.player));
        film.hold(.25);
    }

    private static Vec3 front(int index) {
        var pos = chestAt(index);
        return new Vec3(pos.getX() + .94, pos.getY() + .5, pos.getZ() + .5);
    }

    private void openChest(int index) {
        film.aimFast(front(index));
        context.getInput().pressMouse(RIGHT);
        film.until(client -> client.gui.screen() instanceof AbstractContainerScreen<?>, 40);
        film.hold(.5);
    }

    // What all parts have in common

    /** The mill as a project with a schematic, but nothing of it is built. */
    private void mill() {
        var middle = MIDDLE.above(60);
        emptyFolder();
        put(Windmill.blocks(), middle, Rotation.NONE);
        context.waitTicks(40);
        capture("Windmill", new BlockBox(-7, FLOOR + 60, -17, 7, FLOOR + 77, -7));
        fill(-7, 60, -17, 7, 77, -7, "air");
        run("kill @e[type=item]");
        player.run(client -> {
            project = Session.getNotebook().create();
            project.setName("Windmill");
            Session.getNotebook().setActive(project);
            Sites.choose(project, new Site.Drawing(MILL, Placement.of(MILL_BOX)));
        });
        context.waitTicks(60);
        clear();
    }

    /** Back on the feet, with the note. */
    private void ground(double x, double z, int yaw, int pitch) {
        film.land();
        run("gamemode survival @a");
        run("kill @e[type=item]");
        player.run(client -> Config.NOTE.set(Config.Note.PAPER));
        view(x, z, yaw, pitch);
        quiet();
    }

    /** The camera flies already, and looks at the building all the time. */
    private void opening(String name) {
        film.title(true, name);
        film.fadeIn(.9);
        film.hold(1.9);
        film.title(false);
        film.hold(.3);
        film.voice("hi");
    }

    /** The camera flies already. */
    private void ending() {
        film.say(null, null);
        film.fadeIn(.9);
        film.voice("bye");
        film.pause(.1);
        film.title(true, null);
        film.voice("links");
        film.pause(2.4);
        film.fadeOut(1.2);
    }

    /** One of the choices of the button for the site, as soon as they are there. */
    private void choice(BookWidget site, int index) {
        BookOverlay sheet = player.get(client -> site.getOverlay());
        film.until(client -> sheet.acceptsClick(true), 40);
        film.hold(.3);
        var area = player.get(client -> sheet.getArea());
        point(new Area(area.x(), area.y() + index * 28, area.w(), 28));
        film.click();
    }

    /** A slot of the container that is open. The height is the one of its window, and the top the one of the first row. */
    private void slot(int height, int top, int column, int row) {
        double[] at = player.get(client -> {
            double scale = client.getWindow().getGuiScale();
            return new double[] {((client.getWindow().getGuiScaledWidth() - 176) / 2 + 16 + 18 * column) * scale, ((client.getWindow().getGuiScaledHeight() - height) / 2 + top + 8 + 18 * row) * scale};
        });
        film.point(at[0], at[1]);
    }

    private void click() {
        context.getInput().pressMouse(LEFT);
        film.hold(.2);
    }

    /** Looks at the side of a block, so that the one in the hand gets to this place. */
    private void lay(Vec3 at, BlockPos place) {
        film.aimFast(at);
        context.getInput().pressMouse(RIGHT);
        film.hold(.15);
        player.run(client -> check(!client.level.getBlockState(place).isAir(), "Nothing at " + place + ", but looking at " + client.hitResult.getLocation() + " from " + client.player.position()));
    }

    // In the middle of what is placed
}
