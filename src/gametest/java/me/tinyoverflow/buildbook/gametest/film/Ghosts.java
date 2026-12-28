package me.tinyoverflow.buildbook.gametest.film;

import fi.dy.masa.litematica.render.LitematicaRenderer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.util.profiling.Profiler;

/**
 * Litematica draws the blocks of a schematic in the middle of the picture, where shaders swallow them.
 * For the film and the pictures they are drawn on top of the finished picture instead.
 */
public final class Ghosts {
    private static final boolean LITEMATICA = FabricLoader.getInstance().isModLoaded("litematica");
    private static boolean drawing, onTop;

    private Ghosts() {}

    public static void putOnTop() { onTop = LITEMATICA; }
    public static boolean areOnTop() { return onTop; }
    public static boolean isDrawing() { return drawing; }

    public static void draw() {
        if (!LITEMATICA) return;
        drawing = true;
        try {
            var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            var renderer = LitematicaRenderer.getInstance();
            for (var group : ChunkSectionLayerGroup.values()) renderer.piecewiseDrawBlockLayerGroup(target, group);
            renderer.piecewiseRenderOverlay(Profiler.get());
        } finally {
            drawing = false;
        }
    }
}
