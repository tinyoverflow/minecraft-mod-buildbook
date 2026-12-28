package me.tinyoverflow.buildbook.gametest;

import static me.tinyoverflow.buildbook.gametest.Player.FLOOR;
import static me.tinyoverflow.buildbook.gametest.Player.active;
import static me.tinyoverflow.buildbook.gametest.Player.check;

import com.mojang.blaze3d.platform.InputConstants;
import me.tinyoverflow.buildbook.Progress;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.core.Box;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.settings.Config;
import me.tinyoverflow.buildbook.site.CornerPicker;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;

/** Chooses two corners with the free camera and builds in between. */
public final class SiteGameTest implements FabricClientGameTest {
    private static final String BRICKS = "minecraft:stone_bricks";

    @Override
    public void runTest(ClientGameTestContext context) {
        var player = new Player(context);
        player.german();
        try (var world = context.worldBuilder().create()) {
            player.window(1680, 944, 4);
            player.platform(world);
            var server = world.getServer();
            server.runCommand("fill -3 " + FLOOR + " 6 3 " + FLOOR + " 6 " + BRICKS);
            // A wall that the camera cannot pass.
            server.runCommand("fill -12 " + FLOOR + " -4 12 " + (FLOOR + 12) + " -4 minecraft:glass");
            context.waitTicks(5);
            player.run(client -> {
                active().setName("Haus am See");
                active().add(BRICKS, 64);
                active().add("minecraft:oak_door", 1);
            });

            start(player);
            camera(player);
            corners(player);
            height(player);
            counting(player, server::runCommand);
            onFoot(player);
            interrupted(player, server::runCommand);
        }
        player.run(client -> check(!CornerPicker.isActive() && !CornerPicker.isFlying(), "Still active after leaving"));
    }

    private static void start(Player player) {
        player.open();
        player.tab(BuildScreen.PROJECTS);
        var sheet = player.sheet(player.widget(it -> it.projects.right, "site"));
        var area = player.get(client -> sheet.getArea());
        // The second and last row, because Litematica is not there or has nothing.
        player.click(new me.tinyoverflow.bookbinder.api.Area(area.x(), area.y() + area.h() / 2, area.w(), area.h() / 2));
        player.context().waitFor(client -> CornerPicker.isActive());
        player.run(client -> check(Math.abs(client.gameRenderer.mainCamera().position().y - client.player.getEyeY()) < .05, "The view jumps at the start: " + client.gameRenderer.mainCamera().position()));
        player.run(client -> check(client.gui.screen() == null && client.getCameraEntity() != client.player, "The camera does not fly"));
        player.run(client -> check(!CornerPicker.isPlayerInView(), "The own head is seen from inside"));
        player.context().takeScreenshot("camera-start");
    }

    private static void camera(Player player) {
        var context = player.context();
        var input = context.getInput();
        input.holdKeyFor(InputConstants.KEY_SPACE, 12);
        input.holdKeyFor(InputConstants.KEY_S, 40);
        context.waitTicks(10);
        player.run(client -> {
            var eye = CornerPicker.getCamera().getEyePosition();
            check(eye.y > FLOOR + 4, "Not flown up: " + eye);
            check(eye.z > -3 && eye.z < -2, "Not stopped by the wall: " + eye);
            check(client.player.blockPosition().equals(new BlockPos(0, FLOOR, 0)), "The player has moved");
            check(CornerPicker.isPlayerInView(), "The player is not shown");
        });
        input.lookAt(0, 45);
        context.waitTicks(3);
        input.moveCursor(0, 120);
        context.waitTicks(3);
        player.run(client -> check(client.player.getXRot() == 45 || CornerPicker.getCamera().getXRot() != 0, "Rotation"));
        // Straight to the bricks behind the player.
        look(player, new BlockPos(-3, FLOOR, 6));
        context.takeScreenshot("camera-first");
    }

    private static void look(Player player, BlockPos pos) {
        player.run(client -> {
            var camera = client.getCameraEntity();
            var way = net.minecraft.world.phys.Vec3.atCenterOf(pos).add(0, .5, 0).subtract(camera.getEyePosition());
            camera.setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
            camera.setXRot((float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
        });
        player.context().waitTicks(3);
    }

    private static void corners(Player player) {
        var context = player.context();
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(3);
        look(player, new BlockPos(3, FLOOR - 1, 9));
        context.takeScreenshot("camera-second");
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(5);
        player.run(client -> check(CornerPicker.isFlying() && client.gui.screen() == null && active().getSite() instanceof Site.Corners, "The finished site is not shown"));
        context.takeScreenshot("camera-finished");
        player.run(client -> {
            check(CornerPicker.isPlayerInView(), "The camera is still inside of the player");
            check(client.getEntityRenderDispatcher().extractEntity(client.player, 1).nameTag == null, "The own name is shown");
        });
        context.waitForScreen(BuildScreen.class);
        player.away();
        context.takeScreenshot("site-before");
        player.run(client -> {
            check(client.getCameraEntity() == client.player && !CornerPicker.isActive(), "The camera has not returned");
            var box = ((Site.Corners) active().getSite()).getBox();
            check(box.equals(Box.between(-3, FLOOR, 6, 3, FLOOR - 1, 9)), "Box " + box);
            check(built(BRICKS) == 0, "What stood there counts: " + built(BRICKS));
        });
        var question = player.get(client -> ((BuildScreen) client.gui.screen()).projects.right.find("site", me.tinyoverflow.bookbinder.api.widget.BookWidget.class).orElseThrow().getOverlay());
        check(question.isShowing(), "It does not ask about what stands there");
        player.press(InputConstants.KEY_ESCAPE);
        player.close();
    }

    /** From below the ground up into the air, and to a place where there is nothing at all. */
    private static void height(Player player) {
        var context = player.context();
        var input = context.getInput();
        var before = player.get(client -> active().getSite());
        player.run(client -> CornerPicker.start(active()));
        context.waitTicks(3);
        input.holdKeyFor(InputConstants.KEY_SPACE, 12);
        context.waitTicks(10);
        look(player, new BlockPos(-3, FLOOR - 1, 5));
        input.scroll(-2);
        context.waitTicks(3);
        context.takeScreenshot("camera-lower");
        input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(3);
        look(player, new BlockPos(3, FLOOR - 1, 10));
        // Half a step twice is one.
        input.scroll(.5);
        input.scroll(.5);
        input.scroll(4);
        context.waitTicks(3);
        context.takeScreenshot("camera-higher");
        input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitForScreen(BuildScreen.class);
        player.run(client -> {
            var box = ((Site.Corners) active().getSite()).getBox();
            check(box.equals(Box.between(-3, FLOOR - 3, 5, 3, FLOOR + 4, 10)), "Box " + box);
        });
        player.close();
        player.run(client -> CornerPicker.start(active()));
        context.waitTicks(3);
        look(player, new BlockPos(0, FLOOR + 40, 10));
        context.takeScreenshot("camera-air");
        var eye = player.get(client -> client.getCameraEntity().getEyePosition().add(client.getCameraEntity().getLookAngle().scale(8)));
        input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(3);
        input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitForScreen(BuildScreen.class);
        player.run(client -> {
            var box = ((Site.Corners) active().getSite()).getBox();
            var at = BlockPos.containing(eye);
            check(box.equals(Box.between(at.getX(), at.getY(), at.getZ(), at.getX(), at.getY(), at.getZ())), "Box in the air " + box + " instead of " + at);
            active().setSite(before);
        });
        player.close();
    }

    private static long built(String item) {
        return Progress.of(active(), active().find(item).orElseThrow()).built();
    }

    private static void expect(Player player, String item, long expected, String what) {
        player.context().waitTicks(5);
        player.run(client -> check(built(item) == expected, what + ": " + built(item) + " instead of " + expected));
    }

    private static void counting(Player player, java.util.function.Consumer<String> command) {
        command.accept("fill -3 " + FLOOR + " 7 3 " + FLOOR + " 7 " + BRICKS);
        expect(player, BRICKS, 7, "New blocks");
        command.accept("fill -3 " + FLOOR + " 11 3 " + FLOOR + " 11 " + BRICKS);
        expect(player, BRICKS, 7, "Outside");
        command.accept("setblock 0 " + FLOOR + " 7 minecraft:air");
        expect(player, BRICKS, 6, "Removed again");
        command.accept("setblock 0 " + FLOOR + " 6 minecraft:air");
        command.accept("setblock 0 " + FLOOR + " 6 " + BRICKS);
        expect(player, BRICKS, 6, "Replaced within a tick");
        command.accept("setblock 1 " + FLOOR + " 8 minecraft:oak_door[half=lower]");
        command.accept("setblock 1 " + (FLOOR + 1) + " 8 minecraft:oak_door[half=upper]");
        expect(player, "minecraft:oak_door", 1, "A door has two blocks");
        player.run(client -> active().add("minecraft:cut_copper", 4));
        command.accept("fill 0 " + FLOOR + " 9 1 " + FLOOR + " 9 minecraft:cut_copper");
        command.accept("setblock 0 " + FLOOR + " 9 minecraft:waxed_exposed_cut_copper");
        expect(player, "minecraft:cut_copper", 2, "Old copper");
        player.open();
        player.context().takeScreenshot("site-note");
        player.tab(BuildScreen.PROJECTS);
        player.point(it -> it.projects.right, "site");
        player.context().takeScreenshot("site-tooltip");
        player.close();
    }

    private static void onFoot(Player player) {
        player.run(client -> {
            Config.CAMERA.set(false);
            CornerPicker.start(active());
            check(CornerPicker.isActive() && !CornerPicker.isFlying() && client.getCameraEntity() == client.player, "Not on foot");
        });
        player.context().waitTicks(3);
        int slot = player.get(client -> client.player.getInventory().getSelectedSlot());
        player.context().getInput().scroll(-1);
        player.context().waitTicks(2);
        player.run(client -> check(client.player.getInventory().getSelectedSlot() == slot, "The mouse wheel chooses another slot"));
        player.press(InputConstants.KEY_ESCAPE);
        player.context().waitForScreen(BuildScreen.class);
        player.run(client -> {
            check(!CornerPicker.isActive(), "Escape does not cancel");
            check(((Site.Corners) active().getSite()).getBox().minZ() == 6, "The old site is gone");
            Config.CAMERA.set(true);
        });
        player.close();
    }

    private static void interrupted(Player player, java.util.function.Consumer<String> command) {
        player.run(client -> CornerPicker.start(active()));
        player.context().waitTicks(10);
        command.accept("damage @p 1");
        player.context().waitTicks(5);
        player.run(client -> check(!CornerPicker.isActive() && client.getCameraEntity() == client.player && client.gui.screen() == null, "Damage does not stop the camera"));
        // Golden hearts protect the health, but not the camera.
        command.accept("effect give @p minecraft:absorption 60 1");
        player.context().waitTicks(20);
        player.run(client -> CornerPicker.start(active()));
        player.context().waitTicks(5);
        command.accept("damage @p 1");
        player.context().waitTicks(5);
        player.run(client -> check(!CornerPicker.isActive(), "Damage does not stop the camera with golden hearts"));
        player.run(client -> CornerPicker.start(active()));
        player.context().waitTicks(5);
    }
}
