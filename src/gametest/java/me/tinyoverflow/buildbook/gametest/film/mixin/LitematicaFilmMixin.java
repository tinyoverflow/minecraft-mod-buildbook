package me.tinyoverflow.buildbook.gametest.film.mixin;

import fi.dy.masa.litematica.render.LitematicaRenderer;
import me.tinyoverflow.buildbook.gametest.film.Film;
import me.tinyoverflow.buildbook.gametest.film.Ghosts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LitematicaRenderer.class, remap = false)
abstract class LitematicaFilmMixin {
    @Inject(method = {"piecewiseDrawBlockLayerGroup", "piecewiseRenderOverlay"}, at = @At("HEAD"), cancellable = true)
    private void film$later(CallbackInfo info) {
        if (Film.isRunning() && !Ghosts.isDrawing()) info.cancel();
    }
}
