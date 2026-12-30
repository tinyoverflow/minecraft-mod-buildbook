package me.tinyoverflow.buildbook.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import me.tinyoverflow.bookbinder.api.BookbinderScreen;
import me.tinyoverflow.buildbook.book.BuildScreen;
import me.tinyoverflow.buildbook.book.SchematicView;
import me.tinyoverflow.buildbook.schematic.SchematicFiles;
import me.tinyoverflow.buildbook.settings.Config;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import static me.tinyoverflow.buildbook.gametest.Player.check;

/** Fire and water move in the book, even if nobody touches it and there is none of it in the world. */
public final class MovingGameTest implements FabricClientGameTest {
    /** Longer than any of them needs for one round. Sodium lets each of them finish the first one. */
    private static final int ROUND = 400;

    @Override
    public void runTest(ClientGameTestContext context) {
        var player = new Player(context);
        player.german();
        try (var world = context.worldBuilder().create()) {
            player.window(1680, 944, 4);
            player.platform(world);
            context.waitTicks(ROUND);
            check(changes(player, "Feuer", Blocks.CAMPFIRE), "The campfire does not move");
            check(changes(player, "Wasser", Blocks.WATER), "The water does not move");
            check(!changes(player, "Stein", Blocks.STONE), "The stone moves");
            player.run(client -> Config.MODEL_MOVING.set(false));
            check(!changes(player, "Feuer", Blocks.CAMPFIRE), "The campfire moves, although it is switched off");
        } finally {
            player.run(client -> Config.MODEL_MOVING.set(true));
            for (String it : new String[] {"Feuer", "Wasser", "Stein"}) {
                try {
                    Files.deleteIfExists(SchematicFiles.getFolder().resolve(it + ".nbt"));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        }
    }

    /** Whether the model looks different after a moment. */
    private static boolean changes(Player player, String name, Block block) {
        var context = player.context();
        var all = new LinkedHashMap<BlockPos, BlockState>(Map.of(BlockPos.ZERO, block.defaultBlockState()));
        SchematicGameTest.write(name + ".nbt", all, 1, 1, 1);
        player.open();
        player.tab(BuildScreen.SCHEMATICS);
        player.run(client -> ((BuildScreen) client.gui.screen()).schematics.show(name + ".nbt"));
        var view = (SchematicView) player.widget(it -> it.schematics.right, "view");
        context.waitFor(client -> view.isReady());
        player.away();
        context.waitTicks(20);
        boolean changed = false;
        int[] before = picture(player, view, name + "-0");
        for (int i = 1; i < 4; i++) {
            context.waitTicks(7);
            changed |= !java.util.Arrays.equals(before, picture(player, view, name + "-" + i));
        }
        player.close();
        return changed;
    }

    /** Only the middle of the model, because the world can be seen next to the book. */
    private static int[] picture(Player player, SchematicView view, String name) {
        var file = player.context().takeScreenshot("moving-" + name.toLowerCase(java.util.Locale.ROOT));
        int[] at = player.get(client -> {
            var book = (BookbinderScreen) client.gui.screen();
            double scale = client.getWindow().getGuiScale();
            return new int[] {(int) (book.screenX(view.getArea().getCenterX()) * scale), (int) (book.screenY(view.getArea().getCenterY()) * scale)};
        });
        try (var in = Files.newInputStream(file); var image = NativeImage.read(in)) {
            int half = 60;
            var pixels = new int[4 * half * half];
            for (int i = 0; i < pixels.length; i++) pixels[i] = image.getPixel(at[0] - half + i % (2 * half), at[1] - half + i / (2 * half));
            return pixels;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
