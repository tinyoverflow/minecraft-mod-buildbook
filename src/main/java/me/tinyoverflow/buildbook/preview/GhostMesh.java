package me.tinyoverflow.buildbook.preview;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.api.vertex.VertexFormatElement;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import me.tinyoverflow.buildbook.count.BlockItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockModelLighter;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * The faces of 16 x 16 x 16 blocks. Made in the background, like Minecraft does it for the world.
 *
 * @param moving the textures that change all the time, like fire and water
 */
record GhostMesh(List<Layer> layers, Set<Identifier> moving) implements AutoCloseable {
    enum Look {
        SOLID,
        /** One can look through it, like water and stained glass. */
        CLEAR,
        TEXT,
        /** A text whose texture only has one color. */
        GRAY
    }

    record Kind(Identifier texture, Look look) {}
    /** Something that is not a block. Its place is relative to the section. */
    record Extra(Figure figure, int tint, int light) {}
    record Layer(Kind kind, ByteBufferBuilder memory, MeshData data, ByteBuffer vertices) {}

    private static final Kind SOLID = new Kind(TextureAtlas.LOCATION_BLOCKS, Look.SOLID);
    private static final Kind CLEAR = new Kind(TextureAtlas.LOCATION_BLOCKS, Look.CLEAR);
    /** For what is placed the wrong way around, or is another block. */
    static final int WRONG = 0xffff5048;
    private static final int BYTES = 1 << 14;

    private record Open(ByteBufferBuilder memory, BufferBuilder builder) {
        private static Open create() {
            var memory = new ByteBufferBuilder(BYTES);
            return new Open(memory, new BufferBuilder(memory, PrimitiveTopology.QUADS, DefaultVertexFormat.BLOCK));
        }
    }

    /** Null if there is nothing to see. The faces are relative to the section. */
    static GhostMesh of(GhostBlocks blocks, Map<BlockState, Figure> figures, List<Extra> extras, long section) {
        var client = Minecraft.getInstance();
        var models = client.getModelManager().getBlockStateModelSet();
        // Banners have several layers, so the order matters.
        var open = new LinkedHashMap<Kind, Open>();
        var layers = new ArrayList<Layer>();
        var moving = new HashSet<Identifier>();
        boolean done = false;
        BlockModelLighter.enableCaching();
        try {
            Function<Kind, BufferBuilder> builders = kind -> open.computeIfAbsent(kind, it -> Open.create()).builder;
            Function<ChunkSectionLayer, BufferBuilder> ofLayer = layer -> builders.apply(layer.translucent() ? CLEAR : SOLID);
            var renderer = new ModelBlockRenderer(true, true, client.getBlockColors());
            var fluids = new FluidRenderer(client.getModelManager().getFluidStateModelSet());
            var start = SectionPos.of(section).origin();
            var pos = new BlockPos.MutableBlockPos();
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                pos.setWithOffset(start, x, y, z);
                BlockState state = blocks.getBlockState(pos);
                if (state.isAir()) continue;
                if (!state.getFluidState().isEmpty()) {
                    fluids.tesselate(blocks, pos, ofLayer::apply, state, state.getFluidState());
                    var fluid = client.getModelManager().getFluidStateModelSet().get(state.getFluidState());
                    addMoving(moving, fluid.stillMaterial().sprite());
                    addMoving(moving, fluid.flowingMaterial().sprite());
                }
                int tint = blocks.isWrong(pos) ? WRONG : -1;
                BlockStateModel model = models.get(state);
                boolean faces = state.getRenderShape() == RenderShape.MODEL && hasFaces(model);
                if (faces) {
                    renderer.tesselateBlock((left, top, front, quad, instance) -> {
                        instance.multiplyColor(tint);
                        addMoving(moving, quad.materialInfo().sprite());
                        ofLayer.apply(quad.materialInfo().layer()).putBlockBakedQuad(left, top, front, quad, instance);
                    }, x, y, z, blocks, pos, state, model, state.getSeed(pos));
                }
                Figure figure = figures.get(state);
                int light = LightCoordsUtil.getLightCoords(blocks, pos);
                if (figure != null) {
                    for (var part : figure.parts()) Figure.add(part, builders.apply(new Kind(part.texture(), part.look())), x, y, z, tint, light);
                } else if (!faces && !(state.getBlock() instanceof LiquidBlock) && !BlockItems.of(state).isEmpty()) {
                    // From another mod, for example. Its shape is good enough.
                    var sprite = model.particleMaterial().sprite();
                    addMoving(moving, sprite);
                    for (AABB box : state.getShape(blocks, pos).toAabbs()) addBox(builders.apply(SOLID), box, x, y, z, sprite, tint, light);
                }
            }
            for (Extra it : extras) for (var part : it.figure.parts()) Figure.add(part, builders.apply(new Kind(part.texture(), part.look())), 0, 0, 0, it.tint, it.light);
            open.forEach((kind, it) -> {
                var data = it.builder.build();
                if (data != null) layers.add(new Layer(kind, it.memory, data, plain(data.vertexBuffer(), data.drawState().format(), data.drawState().vertexCount())));
                else it.memory.close();
            });
            done = true;
            return layers.isEmpty() ? null : new GhostMesh(layers, Set.copyOf(moving));
        } finally {
            BlockModelLighter.clearCache();
            if (!done) open.values().forEach(it -> it.memory.close());
        }
    }

    /**
     * Iris adds more to each corner if it draws the world at that moment, but these faces are drawn without it.
     * Whatever does not belong there is taken out, in the same memory.
     */
    static ByteBuffer plain(ByteBuffer vertices, VertexFormat format, int count) {
        VertexFormat wanted = DefaultVertexFormat.BLOCK;
        if (format.equals(wanted)) return vertices;
        int from = format.getVertexSize();
        int to = wanted.getVertexSize();
        var corner = ByteBuffer.allocate(to);
        for (int i = 0; i < count; i++) {
            for (VertexFormatElement it : wanted.getElements()) {
                corner.put(it.offset(), vertices, i * from + format.getElement(it.name()).offset(), it.format().blockSize());
            }
            vertices.put(i * to, corner, 0, to);
        }
        return vertices.slice(0, count * to);
    }

    private static void addMoving(Set<Identifier> moving, TextureAtlasSprite sprite) {
        if (sprite.contents().isAnimated() && sprite.atlasLocation().equals(TextureAtlas.LOCATION_BLOCKS)) moving.add(sprite.contents().name());
    }

    private static boolean hasFaces(BlockStateModel model) {
        var parts = new ArrayList<BlockStateModelPart>();
        model.collectParts(RandomSource.createThreadLocalInstance(0), parts);
        for (var part : parts) {
            if (!part.getQuads(null).isEmpty()) return true;
            for (Direction it : Direction.values()) if (!part.getQuads(it).isEmpty()) return true;
        }
        return false;
    }

    private static void addBox(BufferBuilder builder, AABB box, int x, int y, int z, TextureAtlasSprite sprite, int tint, int light) {
        for (Direction side : Direction.values()) {
            // Two directions along the side, so that the corners go around it as seen from outside.
            Direction up = side.getAxis() == Direction.Axis.Y ? Direction.NORTH : Direction.UP;
            Direction right = switch (side) {
                case NORTH -> Direction.WEST;
                case SOUTH, UP -> Direction.EAST;
                case EAST -> Direction.NORTH;
                case WEST -> Direction.SOUTH;
                case DOWN -> Direction.WEST;
            };
            int shade = switch (side) {
                case UP -> 0xffffffff;
                case DOWN -> 0xff808080;
                case NORTH, SOUTH -> 0xffcccccc;
                case EAST, WEST -> 0xff999999;
            };
            int[][] corners = {{-1, 1}, {-1, -1}, {1, -1}, {1, 1}};
            for (int[] corner : corners) {
                double px = place(box, Direction.Axis.X, side, up, right, corner);
                double py = place(box, Direction.Axis.Y, side, up, right, corner);
                double pz = place(box, Direction.Axis.Z, side, up, right, corner);
                double u = side.getAxis() == Direction.Axis.X ? pz : px;
                double v = side.getAxis() == Direction.Axis.Y ? pz : 1 - py;
                builder.addVertex((float) (x + px), (float) (y + py), (float) (z + pz), ARGB.multiply(shade, tint), sprite.getU((float) Math.clamp(u, 0, 1)), sprite.getV((float) Math.clamp(v, 0, 1)),
                    OverlayTexture.NO_OVERLAY, light, side.getStepX(), side.getStepY(), side.getStepZ());
            }
        }
    }

    private static double place(AABB box, Direction.Axis axis, Direction side, Direction up, Direction right, int[] corner) {
        int way = side.getUnitVec3i().get(axis) + right.getUnitVec3i().get(axis) * corner[0] + up.getUnitVec3i().get(axis) * corner[1];
        return way > 0 ? box.max(axis) : box.min(axis);
    }

    @Override
    public void close() {
        for (Layer it : layers) {
            it.data.close();
            it.memory.close();
        }
    }
}
