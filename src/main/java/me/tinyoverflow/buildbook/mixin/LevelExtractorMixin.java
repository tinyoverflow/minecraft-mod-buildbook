package me.tinyoverflow.buildbook.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import me.tinyoverflow.buildbook.site.CornerPicker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
    /** Minecraft only shows the player if the camera belongs to them. While it flies, they should see where they stand, but not their head from inside. */
    @ModifyExpressionValue(method = "extractVisibleEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;entity()Lnet/minecraft/world/entity/Entity;", ordinal = 3))
    private Entity buildbook$showPlayer(Entity entity) {
        return CornerPicker.isPlayerInView() ? Minecraft.getInstance().player : entity;
    }
}
