package me.tinyoverflow.buildbook.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** How the world shakes, for notes that have to stay at their place in it. */
@Mixin(GameRenderer.class)
public interface GameRendererInvoker {
    @Invoker
    void callBobHurt(CameraRenderState camera, PoseStack pose);

    @Invoker
    void callBobView(CameraRenderState camera, PoseStack pose);
}
