package me.tinyoverflow.buildbook.mixin;

import me.tinyoverflow.buildbook.site.CornerPicker;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hotbar and experience belong to the player, not to the flying camera. */
@Mixin(Hud.class)
abstract class HudMixin {
    @Inject(method = "extractHotbarAndDecorations", at = @At("HEAD"), cancellable = true)
    private void buildbook$hide(CallbackInfo info) {
        if (CornerPicker.isFlying()) info.cancel();
    }
}
