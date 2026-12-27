package me.tinyoverflow.buildbook.gametest;

import static me.tinyoverflow.buildbook.gametest.Player.FLOOR;
import static me.tinyoverflow.buildbook.gametest.Player.active;
import static me.tinyoverflow.buildbook.gametest.Player.check;

import com.mojang.blaze3d.platform.InputConstants;
import me.tinyoverflow.buildbook.Fetching;
import me.tinyoverflow.buildbook.NoteHud;
import me.tinyoverflow.buildbook.Progress;
import me.tinyoverflow.buildbook.compat.Stock;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;

/** Collects from a chest, with and without Stashbook. */
public final class StockGameTest implements FabricClientGameTest {
    private static final BlockPos CHEST = new BlockPos(0, FLOOR, 3);

    @Override
    public void runTest(ClientGameTestContext context) {
        var player = new Player(context);
        boolean stashbook = player.get(client -> Stock.isAvailable());
        String suffix = stashbook ? "" : "-alone";
        player.german();
        try (var world = context.worldBuilder().create()) {
            player.window(1680, 944, 4);
            player.platform(world);
            var server = world.getServer();
            server.runCommand("setblock 0 " + FLOOR + " 3 minecraft:chest[facing=north]{Items:[{Slot:0b,id:\"minecraft:oak_planks\",count:64},{Slot:1b,id:\"minecraft:dirt\",count:9},{Slot:4b,id:\"minecraft:torch\",count:16}]}");
            context.waitTicks(5);
            player.run(client -> {
                active().setName("Haus am See");
                active().add("minecraft:oak_planks", 96);
                // What is stored counts, so 16 more complete it in both cases.
                active().add("minecraft:torch", stashbook ? 32 : 16);
            });
            openChest(player);
            if (stashbook) {
                player.run(client -> Capture.keep());
                context.waitTicks(3);
            }
            // Writes down what the mouse points at.
            note(player);
            player.close();
            context.waitTicks(10);
            player.run(client -> {
                var planks = Progress.of(active(), active().getMaterials().getFirst());
                check(planks.stored() == (stashbook ? 64 : 0), "Stored: " + planks);
            });
            player.open();
            context.takeScreenshot("stock" + suffix);
            player.close();

            player.press(InputConstants.KEY_H);
            player.run(client -> check(Fetching.isActive() && Stock.getHighlighted() == (stashbook ? 1 : 0), "Highlighted: " + Stock.getHighlighted()));
            context.waitTicks(10);
            context.takeScreenshot("fetch" + suffix);
            openChest(player);
            context.takeScreenshot("fetch-slots" + suffix);
            for (int row : new int[] {0, 3}) {
                point(player, 0, row);
                context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                context.waitTicks(2);
            }
            player.run(client -> check(client.player.containerMenu.getCarried().isEmpty() && !client.player.containerMenu.getSlot(0).hasItem(), "Nothing taken"));
            context.waitTicks(5);
            missing(player, stashbook ? 32 : 96, "Taken, but the chest is still open");
            player.close();
            context.waitTicks(5);
            missing(player, 32, "Taken");
            player.press(InputConstants.KEY_H);
            player.run(client -> check(!Fetching.isActive() && Stock.getHighlighted() == 0, "Still highlighted"));

            server.runCommand("give @p minecraft:torch 16");
            player.toast("done.minecraft:torch", "Beisammen: " + (stashbook ? 32 : 16) + " Fackel");
            context.takeScreenshot("toast" + suffix);
            server.runCommand("give @p minecraft:oak_planks 96");
            server.runCommand("give @p minecraft:dirt 64");
            context.waitTicks(15);
            player.toast("all", "Haus am See: Alles beisammen");
            context.takeScreenshot("toast-all" + suffix);
        }
    }

    private static void openChest(Player player) {
        player.run(client -> client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND, new BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(CHEST), Direction.UP, CHEST, false)));
        player.context().waitFor(client -> client.gui.screen() instanceof AbstractContainerScreen<?>);
        player.context().waitTicks(4);
    }

    /** On the note. */
    private static void missing(Player player, long expected, String what) {
        player.run(client -> {
            var line = NoteHud.getShown().lines().stream().filter(it -> it.item().equals("minecraft:oak_planks")).findFirst();
            check(line.isPresent() && line.get().amounts().missing() == expected, what + ": " + NoteHud.getShown());
        });
    }

    /** At a slot of a chest with three rows. The next row is the inventory. */
    private static void point(Player player, int column, int row) {
        var at = player.get(client -> {
            double scale = client.getWindow().getGuiScale();
            return new double[] {(client.gui.screen().width / 2.0 - 88 + 8 + column * 18 + 8) * scale, (client.gui.screen().height / 2.0 - 83 + (row < 3 ? 18 + row * 18 : 85) + 8) * scale};
        });
        player.context().getInput().setCursorPos(at[0], at[1]);
        player.context().waitTicks(2);
    }

    private static void note(Player player) {
        point(player, 1, 0);
        player.press(InputConstants.KEY_J);
        player.toast("noted", "Erde: Notiert, Ziel: 64");
        player.run(client -> check(active().find("minecraft:dirt").isPresent(), "Not written down"));
    }

    /** Only loaded if Stashbook is there. */
    private static final class Capture {
        static void keep() {
            var watch = me.tinyoverflow.stashbook.client.ContainerWatch.INSTANCE;
            watch.toggle(watch.getActive());
        }
    }
}
