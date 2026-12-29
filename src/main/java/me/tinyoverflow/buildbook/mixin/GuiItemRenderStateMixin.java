package me.tinyoverflow.buildbook.mixin;

import me.tinyoverflow.buildbook.preview.Faded;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(GuiItemRenderState.class)
abstract class GuiItemRenderStateMixin implements Faded {
    @Unique
    private float buildbook$alpha = 1;

    @Override
    public float buildbook$getAlpha() { return buildbook$alpha; }

    @Override
    public void buildbook$setAlpha(float alpha) { buildbook$alpha = alpha; }
}
