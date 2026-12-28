package me.tinyoverflow.buildbook.preview;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Quaternionf;

/** Takes the models of a {@link Figure} instead of drawing them. Texts, items and beams are not part of it. */
final class FigureCollector implements SubmitNodeCollector {
    private final List<Figure.Part> parts = new ArrayList<>();

    List<Figure.Part> getParts() { return parts; }

    @Override
    public OrderedSubmitNodeCollector order(int order) { return this; }

    @Override
    public <S> void submitModel(Model<? super S> model, S state, PoseStack pose, RenderType type, int light, int overlay, int color, UvMapping mapping, int outline) {
        var texture = Figure.textureOf(type);
        if (texture == null) return;
        var pen = new Figure.Pen();
        model.setupAnim(state);
        model.renderToBuffer(pose, mapping == null ? pen : mapping.wrap(pen), light, overlay, color);
        if (!pen.getCorners().isEmpty()) parts.add(new Figure.Part(texture, pen.getCorners()));
    }

    @Override
    public void submitShadow(PoseStack pose, float radius, List<EntityRenderState.ShadowPiece> pieces) {}
    @Override
    public void submitNameTag(PoseStack pose, Vec3 at, int offset, Component name, boolean seeThrough, int light, CameraRenderState camera) {}
    @Override
    public void submitText(PoseStack pose, float x, float y, FormattedCharSequence text, boolean shadow, Font.DisplayMode mode, int light, int color, int background, int outline) {}
    @Override
    public void submitTextBackground(PoseStack pose, float x0, float y0, float x1, float y1, int color, Font.DisplayMode mode, int light) {}
    @Override
    public void submitFlame(PoseStack pose, EntityRenderState state, Quaternionf rotation) {}
    @Override
    public void submitLeash(PoseStack pose, EntityRenderState.LeashState state) {}
    @Override
    public <S> void submitCrumblingOverlay(Model<? super S> model, S state, PoseStack pose, RenderType type, int light, int overlay, int color, ModelFeatureRenderer.CrumblingOverlay crumbling) {}
    @Override
    public void submitMovingBlock(PoseStack pose, MovingBlockRenderState state, int outline) {}
    @Override
    public void submitBlockModel(PoseStack pose, RenderType type, List<BlockStateModelPart> parts, int[] tints, int light, int overlay, int outline) {}
    @Override
    public void submitBreakingBlockModel(PoseStack pose, List<BlockStateModelPart> parts, int progress, boolean translucent) {}
    @Override
    public void submitShapeOutline(PoseStack pose, VoxelShape shape, RenderType type, int color, float width, boolean afterTerrain) {}
    @Override
    public void submitItem(PoseStack pose, ItemDisplayContext context, int light, int overlay, int outline, int[] tints, ItemQuads quads, ItemStackRenderState.FoilType foil) {}
    @Override
    public void submitCustomGeometry(PoseStack pose, RenderType type, CustomGeometryRenderer renderer) {}
    @Override
    public void submitQuadParticleGroup(QuadParticleRenderState particles) {}
    @Override
    public void submitGizmoPrimitives(DrawableGizmoPrimitives.Group group, CameraRenderState camera, boolean onTop) {}
}
