package me.tinyoverflow.buildbook.preview;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import me.tinyoverflow.bookbinder.api.Fade;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.joml.Matrix4f;

/** Draws schematics between the other things on the screen. It has its own image, because the one of Minecraft is only for its own models. */
public final class SchematicRenderer extends PictureInPictureRenderer<SchematicPicture> {
    /** The image is that much larger, so the edges are smooth. */
    private static final int SMOOTH = 2;

    /** Everything that changes the image. The time is always 0 if nothing in it moves. */
    private record Drawn(SchematicModel model, int version, int time, boolean lit, double night, float gamma, double turn, double tilt, float scale, float right, float down) {}

    private final Projection projection = new Projection();
    private final ProjectionMatrixBuffer buffer = new ProjectionMatrixBuffer("Buildbook schematic");
    private GpuTexture image;
    private GpuTextureView imageView;
    private GpuTexture depth;
    private GpuTextureView depthView;
    private final DayLight light = new DayLight();
    private Drawn drawn;

    @Override
    public void prepare(SchematicPicture picture, GuiRenderState gui, FeatureRenderDispatcher features, int guiScale) {
        int width = (picture.x1() - picture.x0()) * guiScale * SMOOTH;
        int height = (picture.y1() - picture.y0()) * guiScale * SMOOTH;
        resize(width, height);
        int version = picture.model().work(picture.lit());
        var player = Minecraft.getInstance().player;
        // Textures only change with the ticks of the game, so more often would be a waste.
        int time = picture.moving() && player != null && picture.model().isMoving() ? player.tickCount : 0;
        var now = new Drawn(picture.model(), version, time, picture.lit(), picture.night(), Minecraft.getInstance().options.gamma().get().floatValue(), picture.turn(), picture.tilt(), picture.scale() * guiScale * SMOOTH, picture.right() * guiScale * SMOOTH, picture.down() * guiScale * SMOOTH);
        if (!now.equals(drawn)) {
            drawn = now;
            paint(now, width, height);
        }
        gui.addBlitToCurrentLayer(new BlitRenderState(RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA, TextureSetup.singleTexture(imageView, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)),
            picture.pose(), picture.x0(), picture.y0(), picture.x1(), picture.y1(), 0, 1, 1, 0, Fade.getTint(picture), picture.scissorArea(), null));
    }

    private void paint(Drawn now, int width, int height) {
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(image, GuiRenderer.CLEAR_COLOR, depth, 0);
        var sky = now.lit ? light.at(now.night) : Minecraft.getInstance().gameRenderer.lightmap();
        var schematic = now.model.getSchematic();
        // However far it is zoomed in, nothing is cut off at the front.
        float far = (float) Math.hypot(now.model.getRadius(), schematic.getHeight() / 2.0) * now.scale + 100;
        projection.setupOrtho(-far, far, width, height, true);
        RenderSystem.setProjectionMatrix(buffer.getBuffer(projection), ProjectionType.ORTHOGRAPHIC);
        var view = new Matrix4f().translate(width / 2f + now.right, height / 2f + now.down, 0).scale(now.scale, now.scale, -now.scale)
            // The screen begins at the top, so the building would be upside down.
            .rotateX((float) Math.PI).rotateX((float) Math.toRadians(now.tilt)).rotateY((float) Math.toRadians(now.turn));
        now.model.paint(imageView, depthView, sky, view);
    }

    private void resize(int width, int height) {
        if (image != null && image.getWidth(0) == width && image.getHeight(0) == height) return;
        free();
        var device = RenderSystem.getDevice();
        image = device.createTexture(() -> "Buildbook schematic", GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST, GpuFormat.RGBA8_UNORM, width, height, 1, 1);
        imageView = device.createTextureView(image);
        depth = device.createTexture(() -> "Buildbook schematic depth", GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_DST, GpuFormat.D32_FLOAT, width, height, 1, 1);
        depthView = device.createTextureView(depth);
    }

    private void free() {
        drawn = null;
        if (image == null) return;
        imageView.close();
        image.close();
        depthView.close();
        depth.close();
        image = null;
    }

    @Override
    public void close() {
        super.close();
        free();
        buffer.close();
        light.close();
    }

    @Override
    public Class<SchematicPicture> getRenderStateClass() { return SchematicPicture.class; }

    /** Never called, everything happens in {@link #prepare}. */
    @Override
    protected void renderToTexture(SchematicPicture picture, PoseStack pose, SubmitNodeCollector collector) {}

    @Override
    protected String getTextureLabel() { return "schematic"; }
}
