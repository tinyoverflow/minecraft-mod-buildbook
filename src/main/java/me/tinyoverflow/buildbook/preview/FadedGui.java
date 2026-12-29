package me.tinyoverflow.buildbook.preview;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;

/** Passes everything on to the interface, but half transparent. Only text needs a color that already is. */
final class FadedGui extends GuiRenderState {
    private final GuiRenderState target;
    private final float alpha;

    FadedGui(GuiRenderState target, float alpha) {
        this.target = target;
        this.alpha = alpha;
    }

    int fade(int color) { return Math.round((color >>> 24) * alpha) << 24 | color & 0xffffff; }

    @Override
    public void addGuiElement(GuiElementRenderState element) { target.addGuiElement(new Element(element, this)); }

    @Override
    public void addText(GuiTextRenderState text) { target.addText(text); }

    @Override
    public void addItem(GuiItemRenderState item) {
        ((Faded) (Object) item).buildbook$setAlpha(alpha);
        target.addItem(item);
    }

    private record Element(GuiElementRenderState original, FadedGui gui) implements GuiElementRenderState {
        @Override
        public void buildVertices(VertexConsumer consumer) { original.buildVertices(new Corners(consumer, gui)); }
        @Override
        public RenderPipeline pipeline() { return original.pipeline(); }
        @Override
        public TextureSetup textureSetup() { return original.textureSetup(); }
        @Override
        public ScreenRectangle scissorArea() { return original.scissorArea(); }
        @Override
        public ScreenRectangle bounds() { return original.bounds(); }
    }

    /** The same corners with a weaker color. */
    private record Corners(VertexConsumer to, FadedGui gui) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) { to.addVertex(x, y, z); return this; }
        @Override
        public VertexConsumer setUv(float u, float v) { to.setUv(u, v); return this; }
        @Override
        public VertexConsumer setUv1(int u, int v) { to.setUv1(u, v); return this; }
        @Override
        public VertexConsumer setUv2(int u, int v) { to.setUv2(u, v); return this; }
        @Override
        public VertexConsumer setUv3(float u, float v) { to.setUv3(u, v); return this; }
        @Override
        public VertexConsumer setNormal(float x, float y, float z) { to.setNormal(x, y, z); return this; }
        @Override
        public VertexConsumer setLineWidth(float width) { to.setLineWidth(width); return this; }
        @Override
        public VertexConsumer setColor(int color) { to.setColor(gui.fade(color)); return this; }
        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) { to.setColor(r, g, b, Math.round(a * gui.alpha)); return this; }
    }
}
