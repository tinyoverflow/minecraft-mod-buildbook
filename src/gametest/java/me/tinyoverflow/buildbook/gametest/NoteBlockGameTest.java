package me.tinyoverflow.buildbook.gametest;

import static me.tinyoverflow.buildbook.gametest.Player.FLOOR;
import static me.tinyoverflow.buildbook.gametest.Player.active;
import static me.tinyoverflow.buildbook.gametest.Player.check;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.LinkedHashMap;
import java.util.List;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.bookbinder.api.selection.Placement;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.count.Mistake;
import me.tinyoverflow.buildbook.preview.Marks;
import me.tinyoverflow.buildbook.preview.Preview;
import me.tinyoverflow.buildbook.settings.Config;
import me.tinyoverflow.buildbook.site.Sites;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** A melody whose notes are not right yet. */
public final class NoteBlockGameTest implements FabricClientGameTest {
    private static final String FILE = "Melodie.nbt";
    private static final List<Integer> NOTES = List.of(0, 3, 7, 12, 5);
    private static final List<Block> BELOW = List.of(Blocks.OAK_PLANKS, Blocks.STONE, Blocks.GOLD_BLOCK, Blocks.CLAY, Blocks.GLASS);

    @Override
    public void runTest(ClientGameTestContext context) {
        var player = new Player(context);
        player.german();
        var all = new LinkedHashMap<BlockPos, BlockState>();
        for (int x = 0; x < NOTES.size(); x++) {
            all.put(new BlockPos(x, 0, 0), BELOW.get(x).defaultBlockState());
            all.put(new BlockPos(x, 1, 0), Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.NOTE, NOTES.get(x)));
        }
        SchematicGameTest.write(FILE, all, NOTES.size(), 2, 1);
        try (var world = context.worldBuilder().create()) {
            player.window(1680, 944, 4);
            player.platform(world);
            Shaders.use(context);
            var box = new BlockBox(-2, FLOOR, 4, 2, FLOOR + 1, 4);
            player.run(client -> Sites.choose(active(), new Site.Drawing(FILE, new Placement(box, box, 0))));
            for (int x = 0; x < NOTES.size(); x++) {
                world.getServer().runCommand("setblock " + (x - 2) + " " + FLOOR + " 4 " + BuiltInRegistries.BLOCK.getKey(BELOW.get(x)));
                // The one in the middle is three below the right note, and the last one already too high.
                world.getServer().runCommand("setblock " + (x - 2) + " " + (FLOOR + 1) + " 4 note_block[note=" + (x == 2 ? 4 : x == 4 ? 23 : NOTES.get(x)) + "]");
            }
            context.waitTicks(40);
            context.waitFor(client -> Preview.isReady());
            tuning(player, 2, "last", 7);
            player.run(client -> check(built(5, 2), "Built: " + active().getSite().getTally()));
            tuning(player, 0, "middle", 3);
            // As fast as possible, and more often than needed.
            for (int i = 2; i >= -4; i--) {
                context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                context.waitTick();
                int left = i;
                player.run(client -> check(left <= 0 ? Marks.getProblem() == null : clicks() == left, left + " clicks left, but: " + Marks.getProblem()));
                if (left == 0) context.takeScreenshot("notes-done");
            }
            context.waitTicks(20);
            player.run(client -> check(client.level.getBlockState(new BlockPos(0, FLOOR + 1, 4)).getValue(NoteBlock.NOTE) == 7, "Clicked too far"));
            context.takeScreenshot("notes-tuned");
            player.run(client -> {
                check(built(5, 1), "Built after tuning: " + active().getSite().getTally());
                Config.TUNING.set(false);
            });
            context.waitTicks(20);
            player.run(client -> {
                check(built(5, 0) && Marks.count() == 0, "It still matters: " + active().getSite().getTally());
                Config.TUNING.set(true);
            });
            context.waitTicks(20);
            context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
            context.waitTicks(20);
            player.run(client -> {
                check(Marks.getProblem() == null, "A right note can be changed: " + Marks.getProblem());
                Config.TUNING_STOP.set(false);
            });
            context.waitTicks(5);
            context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
            context.waitTicks(20);
            player.run(client -> check(clicks() == 24, "The player cannot change it any more: " + Marks.getProblem()));
            player.run(client -> Config.TUNING_STOP.set(true));
            // All the way around, with the button held down.
            context.getInput().holdMouseFor(InputConstants.MOUSE_BUTTON_RIGHT, 24 * 4 + 30);
            context.waitTicks(20);
            player.run(client -> check(built(5, 1) && Marks.count() == 1, "It does not matter again: " + active().getSite().getTally()));
        }
    }

    private static boolean built(int count, int wrong) {
        var all = active().getSite().getTally().get("minecraft:note_block");
        return all.built() == count && all.wrong() == wrong;
    }

    private static int clicks() { return Marks.getProblem() instanceof Mistake it && it.getTuning() != null ? it.getTuning().getClicks() : -1; }

    private static void tuning(Player player, int x, String name, int clicks) {
        player.run(client -> {
            var camera = client.getCameraEntity();
            var way = new Vec3(x + .5, FLOOR + 1.5, 4.5).subtract(camera.getEyePosition());
            camera.setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
            camera.setXRot((float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
        });
        player.context().waitTicks(25);
        player.context().takeScreenshot("notes-" + name);
        player.run(client -> check(clicks() == clicks, "Not " + clicks + ": " + Marks.getProblem()));
    }
}
