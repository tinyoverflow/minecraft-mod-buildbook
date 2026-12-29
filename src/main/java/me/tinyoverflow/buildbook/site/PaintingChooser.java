package me.tinyoverflow.buildbook.site;

import me.tinyoverflow.buildbook.settings.Config;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Hangs up the painting of the schematic instead of a random one. The server only accepts such an item in the creative mode,
 * and otherwise it draws lots itself.
 */
public final class PaintingChooser {
    /** Of the menu that Minecraft uses for this, where the hotbar comes after the armor and the backpack. */
    private static final int HOTBAR = 36;
    private static final int OFFHAND = 45;

    private static boolean placing;

    private PaintingChooser() {}

    public static void register() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (placing || !level.isClientSide() || !(player instanceof LocalPlayer local) || !Config.PAINTINGS.get() || !player.hasInfiniteMaterials()) return InteractionResult.PASS;
            var held = player.getItemInHand(hand);
            if (!held.is(Items.PAINTING) || held.has(DataComponents.PAINTING_VARIANT) || hit.getDirection().getAxis().isVertical()) return InteractionResult.PASS;
            var wanted = Sites.findPainting(hit.getBlockPos().relative(hit.getDirection()), hit.getDirection());
            if (wanted == null || !player.isWithinBlockInteractionRange(wanted.getPos().relative(hit.getDirection().getOpposite()), 0)) return InteractionResult.PASS;
            place(local, hand, held, wanted);
            // Otherwise it would be placed a second time.
            return InteractionResult.FAIL;
        });
    }

    private static void place(LocalPlayer player, InteractionHand hand, ItemStack held, Painting wanted) {
        var game = Minecraft.getInstance().gameMode;
        var facing = wanted.getDirection();
        var wall = wanted.getPos().relative(facing.getOpposite());
        int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().getSelectedSlot() : Inventory.SLOT_OFFHAND;
        int place = hand == InteractionHand.MAIN_HAND ? HOTBAR + slot : OFFHAND;
        var chosen = held.copy();
        chosen.set(DataComponents.PAINTING_VARIANT, wanted.getVariant());
        placing = true;
        try {
            player.getInventory().setItem(slot, chosen);
            game.handleCreativeModeItemAdd(chosen, place);
            game.useItemOn(player, hand, new BlockHitResult(Vec3.atCenterOf(wall).relative(facing, .5), facing, wall, false));
        } finally {
            placing = false;
            player.getInventory().setItem(slot, held);
            game.handleCreativeModeItemAdd(held, place);
        }
        player.swing(hand, held.getInteractAnimation(), false);
    }
}
