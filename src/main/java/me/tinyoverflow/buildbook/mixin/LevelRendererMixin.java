package me.tinyoverflow.buildbook.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.commands.RenderPass;
import me.tinyoverflow.buildbook.preview.Marks;
import me.tinyoverflow.buildbook.preview.Preview;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Iris finishes its picture at the same place. The higher priority comes after it. */
@Mixin(value = LevelRenderer.class, priority = 2000)
abstract class LevelRendererMixin {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4fStack;popMatrix()Lorg/joml/Matrix4fStack;", remap = false))
    private void buildbook$drawPreview(CallbackInfo info, @Local(name = "cameraState") CameraRenderState camera) {
        Preview.drawAfterShaders(camera);
    }

    @Inject(method = "executeSolid", at = @At("TAIL"))
    private void buildbook$drawMarks(CallbackInfo info, @Local(argsOnly = true) RenderPass pass) { Marks.drawSolid(pass); }
}
