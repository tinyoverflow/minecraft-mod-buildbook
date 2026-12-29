package me.tinyoverflow.buildbook.preview;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import me.tinyoverflow.buildbook.Buildbook;
import me.tinyoverflow.buildbook.mixin.RenderSetupAccessor;
import me.tinyoverflow.buildbook.mixin.RenderTypeAccessor;
import me.tinyoverflow.buildbook.mixin.TextureBindingAccessor;
import me.tinyoverflow.buildbook.schematic.Fitting;
import me.tinyoverflow.buildbook.schematic.Schematic;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** What Minecraft draws with a figure instead of the model of a block, for example chests, signs and banners. It does not move. */
record Figure(List<Part> parts) {
    /** Far above the world, so that there are no neighbors. */
    private static final BlockPos NOWHERE = new BlockPos(0, 100_000, 0);

    /** All corners with the same texture. */
    record Part(Identifier texture, GhostMesh.Look look, List<Corner> corners) {}

    record Corner(float x, float y, float z, int color, float u, float v, float normalX, float normalY, float normalZ) {}

    /** Null if there is none. Only while drawing, because the models of Minecraft are used. */
    static Figure of(BlockState state, ClientLevel level) {
        if (!(state.getBlock() instanceof EntityBlock block)) return null;
        try {
            BlockEntity entity = block.newBlockEntity(NOWHERE, state);
            if (entity == null) return null;
            entity.setLevel(level);
            var parts = draw(entity, new PoseStack(), FigureCollector.What.MODELS);
            return parts.isEmpty() ? null : new Figure(parts);
        } catch (RuntimeException e) {
            // Blocks of other mods can expect more than there is. A box has to do then.
            Buildbook.LOGGER.warn("{} has no figure in the preview", state, e);
            return null;
        }
    }

    private static <E extends BlockEntity, S extends BlockEntityRenderState> List<Part> draw(E entity, PoseStack pose, FigureCollector.What what) {
        BlockEntityRenderer<E, S> renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(entity);
        if (renderer == null) return List.of();
        S state = renderer.createRenderState();
        renderer.extractRenderState(entity, state, 0, Vec3.atCenterOf(entity.getBlockPos()), null);
        var collector = new FigureCollector(what);
        renderer.submit(state, pose, collector, new CameraRenderState());
        return collector.getParts();
    }

    /** Something of a schematic that is not a block, or the text on a sign without the sign. Its place is relative to the section. Null if it cannot be shown. */
    static Figure of(Fitting fitting, Schematic schematic, ClientLevel level) {
        try {
            var pos = fitting.pos();
            var pose = new PoseStack();
            List<Part> parts;
            if (fitting.kind() == Fitting.Kind.SIGN) {
                var sign = fitting.createSign(level, schematic.get(pos.getX(), pos.getY(), pos.getZ()));
                pose.translate(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
                parts = sign == null ? List.of() : draw(sign, pose, FigureCollector.What.TEXTS);
            } else {
                var entity = fitting.create(level);
                if (entity == null) return null;
                pose.translate(entity.getX() - (pos.getX() & ~15), entity.getY() - (pos.getY() & ~15), entity.getZ() - (pos.getZ() & ~15));
                parts = draw(entity, pose);
            }
            return parts.isEmpty() ? null : new Figure(parts);
        } catch (RuntimeException e) {
            Buildbook.LOGGER.warn("{} has no figure in the preview", fitting.kind(), e);
            return null;
        }
    }

    private static <E extends Entity> List<Part> draw(E entity, PoseStack pose) { return draw(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity), entity, pose); }

    private static <E extends Entity, S extends EntityRenderState> List<Part> draw(EntityRenderer<E, S> renderer, E entity, PoseStack pose) {
        S state = renderer.createRenderState(entity, 1);
        var offset = renderer.getRenderOffset(state);
        pose.translate(offset.x, offset.y, offset.z);
        var collector = new FigureCollector(FigureCollector.What.ALL);
        renderer.submit(state, pose, collector, new CameraRenderState());
        return collector.getParts();
    }

    /** Null if it has none. */
    static Identifier textureOf(net.minecraft.client.renderer.rendertype.RenderType type) {
        var setup = ((RenderTypeAccessor) type).buildbook$getSetup();
        return ((RenderSetupAccessor) (Object) setup).buildbook$getTextures().get("Sampler0") instanceof TextureBindingAccessor it ? it.buildbook$getLocation() : null;
    }

    static void add(Part part, BufferBuilder builder, int x, int y, int z, int tint) {
        for (Corner it : part.corners) {
            builder.addVertex(x + it.x, y + it.y, z + it.z, ARGB.multiply(it.color, tint), it.u, it.v, OverlayTexture.NO_OVERLAY, LightCoordsUtil.FULL_BRIGHT, it.normalX, it.normalY, it.normalZ);
        }
    }

    /** Writes down corners, with the same shade that blocks have on this side. Texts and maps have none. */
    static final class Pen implements VertexConsumer {
        private final List<Corner> corners = new ArrayList<>();
        private float x;
        private float y;
        private float z;
        private float u;
        private float v;
        private int color = -1;
        private float normalX;
        private float normalY;
        private float normalZ;
        /** Only the next corner tells that this one is complete. */
        private boolean open;

        List<Corner> getCorners() {
            finish();
            return corners;
        }

        private void finish() {
            if (!open) return;
            open = false;
            float shade = normalX == 0 && normalY == 0 && normalZ == 0 ? 1 : Math.min(1, normalX * normalX * .6f + normalY * normalY * (normalY > 0 ? 1 : .5f) + normalZ * normalZ * .8f);
            corners.add(new Corner(x, y, z, ARGB.scaleRGB(color, shade), u, v, normalX, normalY, normalZ));
            normalX = normalY = normalZ = 0;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            finish();
            open = true;
            this.x = x;
            this.y = y;
            this.z = z;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) { return setColor(ARGB.color(a, r, g, b)); }

        @Override
        public VertexConsumer setColor(int color) {
            this.color = color;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            this.u = u;
            this.v = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) { return this; }
        @Override
        public VertexConsumer setUv2(int u, int v) { return this; }
        @Override
        public VertexConsumer setUv3(float u, float v) { return this; }
        @Override
        public VertexConsumer setLineWidth(float width) { return this; }

        @Override
        public VertexConsumer setNormal(float normalX, float normalY, float normalZ) {
            this.normalX = normalX;
            this.normalY = normalY;
            this.normalZ = normalZ;
            return this;
        }
    }
}
