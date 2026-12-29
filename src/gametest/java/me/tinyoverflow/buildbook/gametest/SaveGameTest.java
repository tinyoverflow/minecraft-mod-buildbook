package me.tinyoverflow.buildbook.gametest;

import static me.tinyoverflow.buildbook.gametest.Player.FLOOR;
import static me.tinyoverflow.buildbook.gametest.Player.check;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.function.Consumer;
import me.tinyoverflow.bookbinder.internal.selection.SelectionTool;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.schematic.SchematicFiles;
import me.tinyoverflow.buildbook.settings.Config;
import me.tinyoverflow.buildbook.site.BuildSaver;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Marks out a small building, saves it as a schematic, and reads it again. */
public final class SaveGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        var player = new Player(context);
        player.german();
        delete("Mein Turm.litematic");
        delete("Mein Turm (2).litematic");
        try (var world = context.worldBuilder().create()) {
            player.window(1680, 944, 4);
            player.platform(world);
            build(world.getServer()::runCommand);
            context.waitTicks(10);
            save(player);
            untrimmed(player);
            cancel(player);
            nothing(player);
        }
    }

    private static void delete(String file) {
        try {
            Files.deleteIfExists(SchematicFiles.getFolder().resolve(file));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** From -2 to 1, 6 to 8, and three blocks high. */
    private static void build(Consumer<String> command) {
        command.accept("fill -2 " + FLOOR + " 6 1 " + (FLOOR + 1) + " 8 minecraft:stone_bricks hollow");
        command.accept("fill -2 " + (FLOOR + 2) + " 6 1 " + (FLOOR + 2) + " 6 minecraft:oak_stairs[facing=south]");
        command.accept("fill -2 " + (FLOOR + 2) + " 8 1 " + (FLOOR + 2) + " 8 minecraft:oak_stairs[facing=north,half=top]");
        command.accept("setblock 0 " + (FLOOR + 2) + " 7 minecraft:chest[facing=west]");
    }

    private static void look(Player player, Vec3 at) {
        player.run(client -> {
            var camera = client.getCameraEntity();
            var way = at.subtract(camera.getEyePosition());
            camera.setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
            camera.setXRot((float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
        });
        player.context().waitTicks(3);
    }

    /** Everything around the building, with the floor and some air above it. */
    private static void mark(Player player) {
        var context = player.context();
        var input = context.getInput();
        context.waitFor(client -> SelectionTool.isActive() && client.gui.screen() == null);
        input.holdKeyFor(InputConstants.KEY_SPACE, 12);
        context.waitTicks(10);
        look(player, new Vec3(-3.5, FLOOR, 5.5));
        input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(3);
        look(player, new Vec3(4.5, FLOOR, 10.5));
        input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(3);
        input.scroll(7);
        context.waitTicks(3);
        input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(10);
        context.takeScreenshot("save-marked");
        input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitForScreen(BuildScreen.class);
        context.waitTicks(15);
    }

    private static void save(Player player) {
        var context = player.context();
        player.open();
        player.tab(BuildScreen.SCHEMATICS);
        player.point(it -> it.schematics.left, "save");
        context.takeScreenshot("save-button");
        player.click(it -> it.schematics.left, "save");
        mark(player);
        var button = player.widget(it -> it.schematics.left, "save");
        player.run(client -> check(button.getOverlay().isShowing(), "It does not ask for a name"));
        player.press(InputConstants.KEY_RETURN);
        player.run(client -> check(button.getOverlay().isShowing(), "It can be saved without a name"));
        context.getInput().typeChars("Mein Turm");
        context.waitTicks(3);
        player.away();
        context.takeScreenshot("save-name");
        player.press(InputConstants.KEY_RETURN);
        player.toast("schematic", "Bauplan gespeichert: Mein Turm");
        context.takeScreenshot("save-done");
        compare(player, "Mein Turm.litematic", 4);
        player.close();
    }

    private static void compare(Player player, String file, int height) {
        check(SchematicFiles.list().contains(file), "Files: " + SchematicFiles.list());
        var schematic = SchematicFiles.read(file).join();
        check(schematic.getWidth() == 9 && schematic.getHeight() == height && schematic.getDepth() == 6, "Size: " + schematic.getWidth() + " x " + schematic.getHeight() + " x " + schematic.getDepth());
        player.run(client -> {
            for (int x = 0; x < 9; x++) for (int y = 0; y < height; y++) for (int z = 0; z < 6; z++) {
                var there = client.level.getBlockState(new BlockPos(x - 4, y + FLOOR - 1, z + 5));
                check(schematic.get(x, y, z) == there, x + " " + y + " " + z + ": " + schematic.get(x, y, z) + " instead of " + there);
            }
        });
    }

    /** The air stays, and the file gets another name. */
    private static void untrimmed(Player player) {
        player.run(client -> {
            Config.SAVE_TRIMS.set(false);
            BuildSaver.start(false);
        });
        mark(player);
        player.context().getInput().typeChars("Mein Turm");
        player.context().waitTicks(2);
        player.press(InputConstants.KEY_RETURN);
        player.toast("schematic", "Bauplan gespeichert: Mein Turm (2)");
        player.run(client -> Config.SAVE_TRIMS.set(true));
        compare(player, "Mein Turm (2).litematic", 8);
        player.close();
    }

    private static void cancel(Player player) {
        player.run(client -> BuildSaver.start(false));
        player.context().waitFor(client -> SelectionTool.isActive());
        player.context().waitTicks(3);
        player.press(InputConstants.KEY_ESCAPE);
        player.run(client -> check(!SelectionTool.isActive() && client.gui.screen() == null, "The book opens although it was not open before"));
        player.run(client -> BuildSaver.start(true));
        player.context().waitFor(client -> SelectionTool.isActive());
        player.context().waitTicks(3);
        player.press(InputConstants.KEY_ESCAPE);
        player.context().waitForScreen(BuildScreen.class);
        player.close();
    }

    private static void nothing(Player player) {
        var context = player.context();
        player.run(client -> BuildSaver.start(false));
        context.waitFor(client -> SelectionTool.isActive());
        context.waitTicks(3);
        look(player, new Vec3(.5, FLOOR + 40, 10.5));
        for (int i = 0; i < 3; i++) {
            context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            context.waitTicks(3);
        }
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        player.toast("schematic", "Nichts zu speichern: Im markierten Bereich ist nur Luft.");
        player.run(client -> check(client.gui.screen() == null, "It asks for a name although there is nothing"));
    }
}
