package me.tinyoverflow.buildbook.preview;

import me.tinyoverflow.buildbook.count.Clicks;
import me.tinyoverflow.buildbook.settings.Config;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Knows the note of the block the player is tuning before the server answers, and keeps them from changing a right one. */
public final class Tuner {
    private static BlockPos place;
    private static Clicks clicks;

    private Tuner() {}

    public static void register() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            var pos = hit.getBlockPos();
            // The server of a singleplayer world asks too.
            if (!level.isClientSide() || hand != InteractionHand.MAIN_HAND || player.isSpectator()) return InteractionResult.PASS;
            var state = level.getBlockState(pos);
            if (!state.hasProperty(BlockStateProperties.NOTE) || !isTuning(player, hit.getDirection())) return InteractionResult.PASS;
            int note = state.getValue(BlockStateProperties.NOTE);
            if (!pos.equals(place)) {
                place = pos.immutable();
                clicks = new Clicks(note);
            }
            var planned = Config.TUNING.get() && Config.TUNING_STOP.get() ? Preview.getPlanned(pos) : null;
            int wanted = planned != null && planned.getBlock() == state.getBlock() ? planned.getValue(BlockStateProperties.NOTE) : -1;
            if (clicks.click(note, wanted, Util.getMillis())) return InteractionResult.PASS;
            player.sendOverlayMessage(Component.translatable("buildbook.mark.locked"));
            return InteractionResult.FAIL;
        });
    }

    /** Like the game decides it: sneaking places a block, and heads go on top. */
    private static boolean isTuning(Player player, Direction side) {
        if (player.isSecondaryUseActive() && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty())) return false;
        return side != Direction.UP || !player.getMainHandItem().is(ItemTags.NOTE_BLOCK_TOP_INSTRUMENTS);
    }

    /** What is in the world, with the note as it will be in a moment. */
    static BlockState see(BlockPos pos) {
        var state = Minecraft.getInstance().level.getBlockState(pos);
        if (!pos.equals(place) || !state.hasProperty(BlockStateProperties.NOTE)) return state;
        return state.setValue(BlockStateProperties.NOTE, clicks.see(state.getValue(BlockStateProperties.NOTE), Util.getMillis()));
    }

    static void clear() {
        place = null;
        clicks = null;
    }
}
