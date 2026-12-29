package me.tinyoverflow.buildbook.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import me.tinyoverflow.buildbook.preview.Faded;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Minecraft cannot draw items half transparent. */
@Mixin(GuiRenderer.class)
abstract class GuiRendererMixin {
    @ModifyExpressionValue(method = "submitBlitFromItemAtlas", at = @At(value = "CONSTANT", args = "intValue=-1"))
    private int buildbook$fade(int color, @Local(argsOnly = true) GuiItemRenderState item) {
        float alpha = ((Faded) (Object) item).buildbook$getAlpha();
        // The colors in the picture are already multiplied by their alpha.
        return alpha >= 1 ? color : Math.round(alpha * 255) * 0x01010101;
    }
}
