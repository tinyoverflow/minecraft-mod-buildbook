package me.tinyoverflow.buildbook.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.tinyoverflow.buildbook.site.CornerPicker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Shadow @Final private Minecraft minecraft;

    /** Otherwise it would choose another slot. */
    @Inject(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;discreteMouseScroll()Lnet/minecraft/client/OptionInstance;"), cancellable = true)
    private void buildbook$raise(long window, double x, double y, CallbackInfo info) {
        if (!CornerPicker.isActive() || minecraft.gui.screen() != null || minecraft.gui.overlay() != null) return;
        CornerPicker.scroll(y);
        info.cancel();
    }

    @WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void buildbook$turn(LocalPlayer player, double x, double y, Operation<Void> turn) {
        if (CornerPicker.isFlying()) CornerPicker.getCamera().turn(x, y);
        else turn.call(player, x, y);
    }
}
