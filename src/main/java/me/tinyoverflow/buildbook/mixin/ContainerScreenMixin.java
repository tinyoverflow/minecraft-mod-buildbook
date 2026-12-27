package me.tinyoverflow.buildbook.mixin;

import me.tinyoverflow.buildbook.Fetching;
import me.tinyoverflow.buildbook.Keys;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
abstract class ContainerScreenMixin {
    @Shadow
    protected @Nullable Slot hoveredSlot;

    @Inject(method = "extractSlot", at = @At("HEAD"))
    private void buildbook$highlight(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY, CallbackInfo info) {
        Fetching.drawSlot(g, slot);
    }

    /** Screens with a text field handle what is typed before it gets here. */
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void buildbook$note(KeyEvent event, CallbackInfoReturnable<Boolean> info) {
        if (Keys.pressedOver(hoveredSlot, event)) info.setReturnValue(true);
    }
}
