package me.tinyoverflow.buildbook.preview;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongPredicate;
import java.util.function.LongToDoubleFunction;
import me.tinyoverflow.buildbook.Buildbook;
import me.tinyoverflow.buildbook.preview.GhostMesh.Look;
import me.tinyoverflow.buildbook.schematic.Schematic;
import me.tinyoverflow.buildbook.site.Fittings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** The faces of a schematic in the memory of the graphics card, one mesh for each part of 16 x 16 x 16 blocks. Only for the render thread. */
final class GhostMeshes implements AutoCloseable {
    /** Only the nearest surface, otherwise everything inside would shine through. */
    private static final RenderPipeline DEPTH = RenderPipeline.builder(RenderPipelines.BLOCK_SNIPPET).withLocation(Buildbook.id("pipeline/ghost_depth")).withShaderDefine("ALPHA_CUTOUT", .3f)
        .withColorTargetState(new ColorTargetState(Optional.empty(), ColorTargetState.DEFAULT.format(), ColorTargetState.WRITE_NONE)).withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true, 1, 10)).build();
    private static final RenderPipeline COLOR = RenderPipeline.builder(RenderPipelines.BLOCK_SNIPPET).withLocation(Buildbook.id("pipeline/ghost")).withShaderDefine("ALPHA_CUTOUT", .04f)
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false, 1, 10)).build();

    /** For fonts whose textures only have one color, which is how much of a letter is there. */
    private static final RenderPipeline GRAY = RenderPipeline.builder(RenderPipelines.BLOCK_SNIPPET).withLocation(Buildbook.id("pipeline/ghost_text")).withFragmentShader("core/text").withShaderDefine("IS_GRAYSCALE")
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false, 1, 10)).build();

    private record Faces(GhostMesh.Kind kind, GpuBuffer buffer, int indices) {
        private static Faces of(GhostMesh.Layer layer) {
            return new Faces(layer.kind(), RenderSystem.getDevice().createBuffer(() -> "Buildbook ghost", GpuBuffer.USAGE_VERTEX, layer.vertices()), layer.data().drawState().indexCount());
        }
    }

    private record Mesh(List<Faces> faces, Set<Identifier> moving) {
        private int indices() { return faces.stream().mapToInt(Faces::indices).max().orElse(0); }
        private void close() { faces.forEach(it -> it.buffer.close()); }
    }

    /** One time through all parts. */
    private record Step(RenderPipeline pipeline, Look look) {}

    /** What is clear comes last, so that everything behind it is there already. */
    private static final List<Step> STEPS = List.of(new Step(DEPTH, Look.SOLID), new Step(COLOR, Look.SOLID), new Step(COLOR, Look.TEXT), new Step(GRAY, Look.GRAY), new Step(COLOR, Look.CLEAR));

    private record Part(Mesh mesh, GpuBufferSlice transform) {}

    private final Schematic schematic;
    private final ClientLevel level;
    private final Map<Long, Mesh> meshes = new HashMap<>();
    private final Set<Long> dirty;
    /** An empty result is null inside of the future. */
    private final Map<Long, CompletableFuture<GhostMesh>> running = new HashMap<>();
    /** Chests and signs, for example. A new map as soon as something changes, because it is read in the background. */
    private Map<BlockState, Figure> figures = Map.of();
    /** The numbers of what is not a block, by section. */
    private final Map<Long, List<Integer>> fittings = new HashMap<>();
    /** Other textures need other faces. */
    private Object models;
    private int version;

    GhostMeshes(Schematic schematic, ClientLevel level) {
        this.schematic = schematic;
        this.level = level;
        dirty = new HashSet<>(schematic.getSections());
        var all = schematic.getFittings();
        for (int i = 0; i < all.size(); i++) fittings.computeIfAbsent(SectionPos.asLong(all.get(i).pos()), it -> new ArrayList<>()).add(i);
    }

    /** The models of Minecraft can only be used here, and not in the background. */
    private List<GhostMesh.Extra> extras(GhostBlocks blocks, long section) {
        var extras = new ArrayList<GhostMesh.Extra>();
        for (int i : fittings.getOrDefault(section, List.of())) {
            byte look = blocks.looks()[i];
            var fitting = schematic.getFittings().get(i);
            var pos = fitting.pos();
            if (look == Fittings.HIDDEN || !blocks.isInside(pos.getX(), pos.getY(), pos.getZ())) continue;
            var figure = Figure.of(fitting, schematic, level);
            if (figure != null) extras.add(new GhostMesh.Extra(figure, look == Fittings.WRONG ? GhostMesh.WRONG : -1, LightCoordsUtil.getLightCoords(blocks, pos)));
        }
        return extras;
    }

    /** Whether all faces are there. */
    boolean isReady() { return dirty.isEmpty() && running.isEmpty(); }
    boolean isEmpty() { return meshes.isEmpty(); }
    /** Whether there is something like fire or water, which looks different all the time. */
    boolean isMoving() { return meshes.values().stream().anyMatch(it -> !it.moving.isEmpty()); }
    /** Another number as soon as there is something else to see. */
    int getVersion() { return version; }
    /** The faces of a section have to be made again. */
    void renew(long section) { dirty.add(section); }
    /** The same for all of them. Until they are there, the old ones are drawn. */
    void renew() { dirty.addAll(schematic.getSections()); }

    /** Collects what is finished, and starts with what is the nearest. */
    void work(GhostBlocks blocks, LongToDoubleFunction distance) {
        Object now = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        if (now != models) {
            models = now;
            var all = new HashMap<BlockState, Figure>();
            for (BlockState it : schematic.getPalette()) {
                var figure = Figure.of(it, level);
                if (figure != null) all.put(it, figure);
            }
            figures = Map.copyOf(all);
            dirty.addAll(schematic.getSections());
        }
        running.entrySet().removeIf(it -> {
            if (!it.getValue().isDone()) return false;
            replace(it.getKey(), it.getValue());
            return true;
        });
        int free = Math.max(2, Runtime.getRuntime().availableProcessors() / 2) - running.size();
        for (; free > 0 && !dirty.isEmpty(); free--) {
            long best = 0;
            double least = Double.MAX_VALUE;
            for (long it : dirty) {
                if (running.containsKey(it)) continue;
                double far = distance.applyAsDouble(it);
                if (far >= least) continue;
                least = far;
                best = it;
            }
            if (least == Double.MAX_VALUE) return;
            long section = best;
            dirty.remove(section);
            var known = figures;
            var extras = extras(blocks, section);
            running.put(section, CompletableFuture.supplyAsync(() -> GhostMesh.of(blocks, known, extras, section), Util.backgroundExecutor()));
        }
    }

    private void replace(long section, CompletableFuture<GhostMesh> future) {
        if (future.isCompletedExceptionally()) {
            Buildbook.LOGGER.error("A part of the schematic cannot be shown", future.exceptionNow());
            return;
        }
        version++;
        var old = meshes.remove(section);
        if (old != null) old.close();
        try (var mesh = future.join()) {
            if (mesh != null) meshes.put(section, new Mesh(mesh.layers().stream().map(Faces::of).toList(), mesh.moving()));
        }
    }

    /**
     * @param light how each level of light looks, like {@link net.minecraft.client.renderer.Lightmap}
     * @param view turns what is relative to the eye
     * @param eye in the schematic
     * @param visible whether a section can be seen
     */
    void draw(GpuTextureView image, GpuTextureView depth, GpuTextureView light, Matrix4f view, Vector4f color, Vector3d eye, LongPredicate visible) {
        var client = Minecraft.getInstance();
        var parts = new ArrayList<Part>();
        var moving = new HashSet<Identifier>();
        int most = 0;
        for (var it : meshes.entrySet()) {
            long section = it.getKey();
            if (!visible.test(section)) continue;
            var offset = new Vector3f((float) (SectionPos.x(section) * 16 - eye.x), (float) (SectionPos.y(section) * 16 - eye.y), (float) (SectionPos.z(section) * 16 - eye.z));
            parts.add(new Part(it.getValue(), RenderSystem.getDynamicUniforms().writeTransform(view, color, offset, new Matrix4f())));
            most = Math.max(most, it.getValue().indices());
            moving.addAll(it.getValue().moving);
        }
        if (parts.isEmpty()) return;
        // Sodium stops the textures that nobody can see in the world. It thinks that someone needs those that were asked for.
        if (client.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS) instanceof TextureAtlas atlas) moving.forEach(atlas::getSprite);
        var indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        var indexBuffer = indices.getBuffer(most);
        // They can be loaded only now, and that has to be over before anything is drawn.
        var textures = new HashMap<Identifier, AbstractTexture>();
        for (Part part : parts) for (Faces it : part.mesh.faces) textures.computeIfAbsent(it.kind.texture(), client.getTextureManager()::getTexture);
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Buildbook ghost", image, Optional.empty(), depth, OptionalDouble.empty())) {
            for (Step step : STEPS) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(step.pipeline));
                RenderSystem.bindDefaultUniforms(pass);
                Identifier bound = null;
                pass.setUniform("Sampler2", light, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
                pass.setIndexBuffer(indexBuffer, indices.type());
                for (Part part : parts) {
                    pass.setUniform("DynamicTransforms", part.transform);
                    for (Faces faces : part.mesh.faces) {
                        if (faces.kind.look() != step.look) continue;
                        if (!faces.kind.texture().equals(bound)) {
                            bound = faces.kind.texture();
                            var texture = textures.get(bound);
                            pass.setUniform("Sampler0", texture.getTextureView(), texture.getSampler());
                        }
                        pass.setVertexBuffer(0, faces.buffer.slice());
                        pass.drawIndexed(faces.indices, 1, 0, 0, 0);
                    }
                }
            }
        }
    }

    @Override
    public void close() {
        meshes.values().forEach(Mesh::close);
        meshes.clear();
        running.values().forEach(it -> it.thenAccept(mesh -> {
            if (mesh != null) mesh.close();
        }));
        running.clear();
    }
}
