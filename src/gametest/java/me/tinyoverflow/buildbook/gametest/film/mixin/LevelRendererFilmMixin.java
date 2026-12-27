package me.tinyoverflow.buildbook.gametest.film.mixin;

import me.tinyoverflow.buildbook.gametest.film.Film;
import me.tinyoverflow.buildbook.gametest.film.Ghosts;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Iris finishes its picture at the same place. The higher priority makes this run after it. */
@Mixin(value = LevelRenderer.class, priority = 3000)
abstract class LevelRendererFilmMixin {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4fStack;popMatrix()Lorg/joml/Matrix4fStack;", remap = false))
    private void film$ghosts(CallbackInfo info) {
        if (Film.isRunning()) Ghosts.draw();
    }
}
