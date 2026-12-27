package me.tinyoverflow.buildbook.mixin;

import me.tinyoverflow.buildbook.site.CornerPicker;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "handleKeybinds", at = @At("HEAD"), cancellable = true)
    private void buildbook$pick(CallbackInfo info) {
        if (!CornerPicker.isActive()) return;
        CornerPicker.handleKeys((Minecraft) (Object) this);
        info.cancel();
    }

    /** That is also called when the window loses the focus, which should not cancel anything. */
    @Inject(method = "pauseGame", at = @At("HEAD"), cancellable = true)
    private void buildbook$cancel(CallbackInfo info) {
        if (!CornerPicker.isActive() || !((Minecraft) (Object) this).isWindowActive()) return;
        CornerPicker.cancel();
        info.cancel();
    }
}
