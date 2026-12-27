package me.tinyoverflow.buildbook.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import me.tinyoverflow.buildbook.site.CornerPicker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {
    /** Minecraft never shows players their own name, but takes the free camera for somebody else. */
    @ModifyReturnValue(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("RETURN"))
    private boolean buildbook$hideOwnName(boolean shown, LivingEntity entity) {
        return shown && !(CornerPicker.isFlying() && entity == Minecraft.getInstance().player);
    }
}
