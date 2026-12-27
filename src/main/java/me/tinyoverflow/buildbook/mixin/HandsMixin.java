package me.tinyoverflow.buildbook.mixin;

import me.tinyoverflow.buildbook.site.CornerPicker;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The hands stay with the player while the camera flies. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class HandsMixin {
    @Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void buildbook$hide(CallbackInfo info) {
        if (CornerPicker.isFlying()) info.cancel();
    }
}
