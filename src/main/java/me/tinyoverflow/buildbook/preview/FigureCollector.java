package me.tinyoverflow.buildbook.preview;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MeshView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Takes the models of a {@link Figure} instead of drawing them. */
final class FigureCollector implements SubmitNodeCollector {
    enum What {
        /** Without beams and texts. For blocks. */
        MODELS,
        TEXTS,
        /** Without names and shadows. For entities. */
        ALL
    }

    private final What what;
    private final List<Figure.Part> parts = new ArrayList<>();

    FigureCollector(What what) { this.what = what; }

    /** Does nothing if it has no texture of its own. */
    private void add(RenderType type, Consumer<Figure.Pen> action) {
        var texture = Figure.textureOf(type);
        // The shine of enchanted items moves.
        if (texture == null || texture.getPath().contains("enchanted_glint")) return;
        var pen = new Figure.Pen();
        action.accept(pen);
        if (pen.getCorners().isEmpty()) return;
        var look = what != What.TEXTS ? GhostMesh.Look.SOLID : type.pipeline().getLocation().getPath().contains("grayscale") ? GhostMesh.Look.GRAY : GhostMesh.Look.TEXT;
        parts.add(new Figure.Part(texture, look, pen.getCorners()));
    }

    private static int tint(BakedQuad quad, int[] tints) {
        int index = quad.materialInfo().tintIndex();
        return quad.materialInfo().isTinted() && index < tints.length ? ARGB.opaque(tints[index]) : -1;
    }

    /** Fabric has models of its own, which can also be a part of those of Minecraft. */
    private void add(PoseStack pose, QuadView quad, RenderType type, int[] tints) {
        int tint = quad.tintIndex() >= 0 && quad.tintIndex() < tints.length ? ARGB.opaque(tints[quad.tintIndex()]) : -1;
        add(type, pen -> {
            for (int i = 0; i < 4; i++) {
                var normal = quad.hasNormal(i) ? quad.copyNormal(i, new Vector3f()) : new Vector3f(quad.faceNormal());
                pen.addVertex(pose.last(), quad.x(i), quad.y(i), quad.z(i)).setColor(ARGB.multiply(quad.color(i), tint)).setUv(quad.u(i), quad.v(i)).setNormal(pose.last(), normal.x, normal.y, normal.z);
            }
        });
    }

    @Override
    public void submitBlockModel(PoseStack pose, Function<ChunkSectionLayer, RenderType> types, boolean translucent, List<BlockStateModelPart> parts, Mesh mesh, int[] tints, int light, int overlay, int outline) {
        submitBlockModel(pose, types.apply(ChunkSectionLayer.SOLID), parts, tints, light, overlay, outline);
        if (what == What.ALL) mesh.forEach(it -> add(pose, it, types.apply(it.chunkLayer()), tints));
    }

    @Override
    public void submitItem(PoseStack pose, ItemDisplayContext context, int light, int overlay, int outline, int[] tints, ItemQuads quads, MeshView mesh, ItemStackRenderState.FoilType foil) {
        submitItem(pose, context, light, overlay, outline, tints, quads, foil);
        if (what == What.ALL) mesh.forEach(it -> add(pose, it, it.itemRenderType(), tints));
    }

    private void add(PoseStack pose, BakedQuad quad, RenderType type, int[] tints) {
        var instance = new QuadInstance();
        instance.setColor(tint(quad, tints));
        add(type, pen -> pen.putBakedQuad(pose.last(), quad, instance));
    }

    List<Figure.Part> getParts() { return parts; }

    @Override
    public OrderedSubmitNodeCollector order(int order) { return this; }

    @Override
    public <S> void submitModel(Model<? super S> model, S state, PoseStack pose, RenderType type, int light, int overlay, int color, UvMapping mapping, int outline) {
        if (what == What.TEXTS) return;
        model.setupAnim(state);
        add(type, pen -> model.renderToBuffer(pose, mapping == null ? pen : mapping.wrap(pen), light, overlay, color));
    }

    @Override
    public void submitShadow(PoseStack pose, float radius, List<EntityRenderState.ShadowPiece> pieces) {}
    @Override
    public void submitNameTag(PoseStack pose, Vec3 at, int offset, Component name, boolean seeThrough, int light, CameraRenderState camera) {}
    @Override
    public void submitText(PoseStack pose, float x, float y, FormattedCharSequence text, boolean shadow, Font.DisplayMode mode, int light, int color, int background, int outline) {
        if (what != What.TEXTS) return;
        var font = Minecraft.getInstance().font;
        if (outline != 0) add(pose, font.prepare8xTextOutline(text, x, y, outline), mode);
        add(pose, font.prepareText(text, x, y, color, shadow, false, background), mode);
    }

    private void add(PoseStack pose, Font.PreparedText text, Font.DisplayMode mode) {
        text.visit(new Font.GlyphVisitor() {
            @Override
            public void acceptRenderable(TextRenderable it) { add(it.renderType(mode), pen -> it.render(pose.last().pose(), pen, LightCoordsUtil.FULL_BRIGHT, false)); }
        });
    }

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
    public void submitBlockModel(PoseStack pose, RenderType type, List<BlockStateModelPart> parts, int[] tints, int light, int overlay, int outline) {
        if (what != What.ALL) return;
        for (var part : parts) {
            for (var it : part.getQuads(null)) add(pose, it, type, tints);
            for (Direction side : Direction.values()) for (var it : part.getQuads(side)) add(pose, it, type, tints);
        }
    }

    @Override
    public void submitBreakingBlockModel(PoseStack pose, List<BlockStateModelPart> parts, int progress, boolean translucent) {}
    @Override
    public void submitShapeOutline(PoseStack pose, VoxelShape shape, RenderType type, int color, float width, boolean afterTerrain) {}
    @Override
    public void submitItem(PoseStack pose, ItemDisplayContext context, int light, int overlay, int outline, int[] tints, ItemQuads quads, ItemStackRenderState.FoilType foil) {
        if (what == What.ALL) for (var it : quads.all()) add(pose, it, it.materialInfo().itemRenderType(), tints);
    }

    @Override
    public void submitCustomGeometry(PoseStack pose, RenderType type, CustomGeometryRenderer renderer) {
        if (what == What.ALL) add(type, pen -> renderer.render(pose.last(), pen));
    }

    @Override
    public void submitQuadParticleGroup(QuadParticleRenderState particles) {}
    @Override
    public void submitGizmoPrimitives(DrawableGizmoPrimitives.Group group, CameraRenderState camera, boolean onTop) {}
}
