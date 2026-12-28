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
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** What Minecraft draws with a figure instead of the model of a block, for example chests, signs and banners. It does not move. */
record Figure(List<Part> parts) {
    /** Far above the world, so that there are no neighbors. */
    private static final BlockPos NOWHERE = new BlockPos(0, 100_000, 0);

    /** All corners with the same texture. */
    record Part(Identifier texture, List<Corner> corners) {}

    record Corner(float x, float y, float z, int color, float u, float v, float normalX, float normalY, float normalZ) {}

    /** Null if there is none. Only while drawing, because the models of Minecraft are used. */
    static Figure of(BlockState state, ClientLevel level) {
        if (!(state.getBlock() instanceof EntityBlock block)) return null;
        try {
            BlockEntity entity = block.newBlockEntity(NOWHERE, state);
            if (entity == null) return null;
            entity.setLevel(level);
            var parts = draw(entity);
            return parts.isEmpty() ? null : new Figure(parts);
        } catch (RuntimeException e) {
            // Blocks of other mods can expect more than there is. A box has to do then.
            Buildbook.LOGGER.warn("{} has no figure in the preview", state, e);
            return null;
        }
    }

    private static <E extends BlockEntity, S extends BlockEntityRenderState> List<Part> draw(E entity) {
        BlockEntityRenderer<E, S> renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(entity);
        if (renderer == null) return List.of();
        S state = renderer.createRenderState();
        renderer.extractRenderState(entity, state, 0, Vec3.atCenterOf(NOWHERE), null);
        var collector = new FigureCollector();
        renderer.submit(state, new PoseStack(), collector, new CameraRenderState());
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

    /** Writes down corners, with the same shade that blocks have on this side. */
    static final class Pen implements VertexConsumer {
        private final List<Corner> corners = new ArrayList<>();
        private float x;
        private float y;
        private float z;
        private float u;
        private float v;
        private int color = -1;

        List<Corner> getCorners() { return corners; }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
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

        /** Always the last one of a corner. */
        @Override
        public VertexConsumer setNormal(float normalX, float normalY, float normalZ) {
            float shade = Math.min(1, normalX * normalX * .6f + normalY * normalY * (normalY > 0 ? 1 : .5f) + normalZ * normalZ * .8f);
            corners.add(new Corner(x, y, z, ARGB.scaleRGB(color, shade), u, v, normalX, normalY, normalZ));
            return this;
        }
    }
}
