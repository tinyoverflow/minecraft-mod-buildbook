package me.tinyoverflow.buildbook.mixin;

import me.tinyoverflow.buildbook.site.CornerPicker;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The server still has to know where the player is, for example when water carries them away while the camera flies. */
@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
    @Inject(method = "isControlledCamera", at = @At("HEAD"), cancellable = true)
    private void buildbook$stay(CallbackInfoReturnable<Boolean> info) {
        if (CornerPicker.isFlying()) info.setReturnValue(true);
    }
}
