package me.tinyoverflow.buildbook.preview;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.buildbook.Buildbook;
import me.tinyoverflow.buildbook.schematic.Layers;
import me.tinyoverflow.buildbook.schematic.Layout;
import me.tinyoverflow.buildbook.schematic.Schematic;
import me.tinyoverflow.buildbook.settings.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * A schematic as a translucent building. Its faces stay in the memory of the graphics card and are not turned,
 * so it can be moved and turned without making them again.
 */
final class Ghost implements AutoCloseable {
    /** Blocks from the middle of a section to its corners. */
    private static final double SECTION = 14;
    /** How fast it follows, like the box around it. */
    private static final double SPEED = 22;

    /** Only the nearest surface, otherwise everything inside would shine through. */
    private static final RenderPipeline DEPTH = RenderPipeline.builder(RenderPipelines.BLOCK_SNIPPET).withLocation(Buildbook.id("pipeline/ghost_depth")).withShaderDefine("ALPHA_CUTOUT", .3f)
        .withColorTargetState(new ColorTargetState(Optional.empty(), ColorTargetState.DEFAULT.format(), ColorTargetState.WRITE_NONE)).withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true, 1, 10)).build();
    private static final RenderPipeline COLOR = RenderPipeline.builder(RenderPipelines.BLOCK_SNIPPET).withLocation(Buildbook.id("pipeline/ghost")).withShaderDefine("ALPHA_CUTOUT", .04f)
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false, 1, 10)).build();

    private record Faces(GhostMesh.Kind kind, GpuBuffer buffer, int indices) {
        private static Faces of(GhostMesh.Layer layer) {
            return new Faces(layer.kind(), RenderSystem.getDevice().createBuffer(() -> "Buildbook ghost", GpuBuffer.USAGE_VERTEX, layer.vertices()), layer.data().drawState().indexCount());
        }
    }

    private record Mesh(List<Faces> faces) {
        private int indices() { return faces.stream().mapToInt(Faces::indices).max().orElse(0); }
        private void close() { faces.forEach(it -> it.buffer.close()); }
    }

    /** One time through all parts. */
    private record Step(RenderPipeline pipeline, boolean clear) {}

    /** What is clear comes last, so that everything behind it is there already. */
    private static final List<Step> STEPS = List.of(new Step(DEPTH, false), new Step(COLOR, false), new Step(COLOR, true));

    private record Part(Mesh mesh, GpuBufferSlice transform) {}

    private final Schematic schematic;
    private final ClientLevel level;
    private final Map<Long, BitSet> built = new ConcurrentHashMap<>();
    /** Placed, but the wrong way around, or another block. */
    private final Map<Long, BitSet> wrong = new ConcurrentHashMap<>();
    private boolean marking = Config.GHOST_WRONG.get();
    private final Map<Long, Mesh> meshes = new HashMap<>();
    private final Set<Long> dirty;
    /** An empty result is null inside of the future. */
    private final Map<Long, CompletableFuture<GhostMesh>> running = new HashMap<>();
    /** Chests and signs, for example. A new map as soon as something changes, because it is read in the background. */
    private Map<BlockState, Figure> figures = Map.of();
    /** Other textures need other faces. */
    private Object models;
    private Layout layout;
    private BlockBox box;
    private Layers layers = Layers.PLAIN;
    /** The highest layer that can be seen, from the bottom of the schematic. */
    private int top = Layers.ALL;
    /** Where it is drawn. It follows the layout. */
    private Vec3 middle;
    private double angle;

    Ghost(Schematic schematic, ClientLevel level) {
        this.schematic = schematic;
        this.level = level;
        dirty = new HashSet<>(schematic.getSections());
    }

    Schematic getSchematic() { return schematic; }
    ClientLevel getLevel() { return level; }
    Layout getLayout() { return layout; }
    /** Whether all faces are there. */
    boolean isReady() { return dirty.isEmpty() && running.isEmpty(); }

    void setLayout(Layout layout) {
        if (layout.equals(this.layout)) return;
        this.layout = layout;
        BlockBox now = layout.localBox();
        if (!now.equals(box)) {
            // The faces next to a cut change too.
            for (long it : schematic.getSections()) if (box == null || !inside(box, it).equals(inside(now, it))) dirty.add(it);
            box = now;
        }
    }

    void setTop(Layers layers, int top) {
        if (top == this.top && (top == Layers.ALL || layers == this.layers)) return;
        long low = Math.min(top, this.top);
        long high = Math.max(top, this.top);
        for (long it : schematic.getSections()) {
            // The faces between what can be seen and what cannot change too.
            int bottom = SectionPos.y(it) * 16;
            if (bottom + 15 >= low && bottom <= high + 1 || layers.hasOthers(it) || this.layers.hasOthers(it)) dirty.add(it);
        }
        this.layers = layers;
        this.top = top;
    }

    /** The part of a box that has something to do with a section. */
    private static List<Integer> inside(BlockBox box, long section) {
        int x = SectionPos.x(section) * 16 - 1;
        int y = SectionPos.y(section) * 16 - 1;
        int z = SectionPos.z(section) * 16 - 1;
        return List.of(Math.clamp(box.minX(), x, x + 18), Math.clamp(box.minY(), y, y + 18), Math.clamp(box.minZ(), z, z + 18),
            Math.clamp(box.maxX(), x - 1, x + 17), Math.clamp(box.maxY(), y - 1, y + 17), Math.clamp(box.maxZ(), z - 1, z + 17));
    }

    BitSet getBuilt(long section) { return built.get(section); }
    BitSet getWrong(long section) { return wrong.get(section); }

    /** What is built cannot be seen anymore, and what is wrong is red. The sets belong to it from now on. */
    void setBuilt(long section, BitSet done, BitSet turned) {
        var known = wrong.put(section, turned);
        if (known == null ? !turned.isEmpty() : !known.equals(turned)) dirty.add(section);
        var before = built.put(section, done);
        if (before == null ? !done.isEmpty() : !before.equals(done)) touch(section);
    }

    /** What is wrong and can be seen, with the position in the world. Only parts that are at most that many blocks away. */
    void forWrong(Vec3 from, double reach, Consumer<BlockPos.MutableBlockPos> action) {
        if (layout == null) return;
        var pos = new BlockPos.MutableBlockPos();
        wrong.forEach((section, bits) -> {
            int left = SectionPos.x(section) * 16;
            int bottom = SectionPos.y(section) * 16;
            int front = SectionPos.z(section) * 16;
            double far = reach + SECTION;
            if (bits.isEmpty() || from.distanceToSqr(layout.worldX(left + 8, front + 8), layout.worldY(bottom + 8), layout.worldZ(left + 8, front + 8)) > far * far) return;
            for (int i = bits.nextSetBit(0); i >= 0; i = bits.nextSetBit(i + 1)) {
                int x = left + (i & 15);
                int y = bottom + (i >> 8);
                int z = front + (i >> 4 & 15);
                if (!box.contains(x, y, z) || top != Layers.ALL && layers.of(x, y, z) > top) continue;
                action.accept(pos.set(layout.worldX(x, z), layout.worldY(y), layout.worldZ(x, z)));
            }
        });
    }

    /** What should be at this place in the world. */
    BlockState getWanted(BlockPos pos) {
        return schematic.get(layout.localX(pos.getX(), pos.getZ()), layout.localY(pos.getY()), layout.localZ(pos.getX(), pos.getZ())).rotate(layout.rotation());
    }

    private void touch(long section) {
        for (int[] it : new int[][] {{0, 0, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) {
            long next = SectionPos.offset(section, it[0], it[1], it[2]);
            if (schematic.getSections().contains(next)) dirty.add(next);
        }
    }

    /** Collects what is finished, and starts with what is next to the camera. */
    private void work(Vec3 camera) {
        var client = Minecraft.getInstance();
        if (marking != Config.GHOST_WRONG.get()) {
            marking = !marking;
            wrong.forEach((section, turned) -> {
                if (!turned.isEmpty()) dirty.add(section);
            });
        }
        Object now = client.getModelManager().getBlockStateModelSet();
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
                double distance = center(it).distanceSquared(camera.x, camera.y, camera.z);
                if (distance >= least) continue;
                least = distance;
                best = it;
            }
            if (least == Double.MAX_VALUE) return;
            long section = best;
            dirty.remove(section);
            var known = figures;
            var blocks = new GhostBlocks(schematic, box, built, marking ? wrong : Map.of(), layers, top, level, BlockPos.containing(camera));
            running.put(section, CompletableFuture.supplyAsync(() -> GhostMesh.of(blocks, known, section), Util.backgroundExecutor()));
        }
    }

    private void replace(long section, CompletableFuture<GhostMesh> future) {
        if (future.isCompletedExceptionally()) {
            Buildbook.LOGGER.error("A part of the schematic cannot be shown", future.exceptionNow());
            return;
        }
        var old = meshes.remove(section);
        if (old != null) old.close();
        try (var mesh = future.join()) {
            if (mesh != null) meshes.put(section, new Mesh(mesh.layers().stream().map(Faces::of).toList()));
        }
    }

    /** The middle of a section in the world. */
    private Vector3d center(long section) { return turn(new Vector3d(SectionPos.x(section) * 16 + 8, SectionPos.y(section) * 16 + 8, SectionPos.z(section) * 16 + 8)); }

    private Vector3d turn(Vector3d local) {
        return local.sub(schematic.getWidth() / 2.0, schematic.getHeight() / 2.0, schematic.getDepth() / 2.0).rotateY(angle).add(middle.x, middle.y, middle.z);
    }

    private void follow(double seconds) {
        BlockBox limit = layout.placement().limit();
        var goal = new Vec3((limit.minX() + limit.maxX() + 1) / 2.0, (limit.minY() + limit.maxY() + 1) / 2.0, (limit.minZ() + limit.maxZ() + 1) / 2.0);
        double turned = -Math.PI / 2 * layout.placement().turns();
        double part = middle == null ? 1 : 1 - Math.exp(-seconds * SPEED);
        middle = middle == null ? goal : middle.lerp(goal, part);
        // The short way around.
        double left = Math.IEEEremainder(turned - angle, 2 * Math.PI);
        angle = Math.abs(left) < 1e-4 ? turned : angle + left * part;
    }

    void draw(Vec3 camera, Frustum frustum, double seconds, float alpha) {
        follow(seconds);
        work(camera);
        if (meshes.isEmpty()) return;
        var client = Minecraft.getInstance();
        // Everything is relative to the camera, but not turned yet. So the fog is right too.
        var eye = new Vector3d(camera.x - middle.x, camera.y - middle.y, camera.z - middle.z).rotateY(-angle).add(schematic.getWidth() / 2.0, schematic.getHeight() / 2.0, schematic.getDepth() / 2.0);
        var view = new Matrix4f(RenderSystem.getModelViewStack()).rotateY((float) angle);
        var color = new Vector4f(.88f, .96f, 1, alpha);
        var parts = new ArrayList<Part>();
        int most = 0;
        for (var it : meshes.entrySet()) {
            var at = center(it.getKey());
            if (!frustum.isVisible(new AABB(at.x - SECTION, at.y - SECTION, at.z - SECTION, at.x + SECTION, at.y + SECTION, at.z + SECTION))) continue;
            var offset = new Vector3f((float) (SectionPos.x(it.getKey()) * 16 - eye.x), (float) (SectionPos.y(it.getKey()) * 16 - eye.y), (float) (SectionPos.z(it.getKey()) * 16 - eye.z));
            parts.add(new Part(it.getValue(), RenderSystem.getDynamicUniforms().writeTransform(view, color, offset, new Matrix4f())));
            most = Math.max(most, it.getValue().indices());
        }
        if (parts.isEmpty()) return;
        var indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        var indexBuffer = indices.getBuffer(most);
        // They can be loaded only now, and that has to be over before anything is drawn.
        var textures = new HashMap<Identifier, AbstractTexture>();
        for (Part part : parts) for (Faces it : part.mesh.faces) textures.computeIfAbsent(it.kind.texture(), client.getTextureManager()::getTexture);
        var target = client.gameRenderer.mainRenderTarget();
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Buildbook ghost", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
            for (Step step : STEPS) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(step.pipeline));
                RenderSystem.bindDefaultUniforms(pass);
                Identifier bound = null;
                pass.setUniform("Sampler2", client.gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
                pass.setIndexBuffer(indexBuffer, indices.type());
                for (Part part : parts) {
                    pass.setUniform("DynamicTransforms", part.transform);
                    for (Faces faces : part.mesh.faces) {
                        if (faces.kind.clear() != step.clear) continue;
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
