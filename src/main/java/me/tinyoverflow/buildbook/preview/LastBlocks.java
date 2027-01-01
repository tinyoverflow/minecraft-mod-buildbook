package me.tinyoverflow.buildbook.preview;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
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
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import me.tinyoverflow.bookbinder.api.selection.Selection;
import me.tinyoverflow.buildbook.Buildbook;
import me.tinyoverflow.buildbook.ItemIds;
import me.tinyoverflow.buildbook.Progress;
import me.tinyoverflow.buildbook.Session;
import me.tinyoverflow.buildbook.core.Site;
import me.tinyoverflow.buildbook.settings.Config;
import me.tinyoverflow.buildbook.site.Sites;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Frames around the last places where the block in the hand belongs. They are seen through walls, because those are the ones one has overlooked. */
public final class LastBlocks {
    private static final Identifier FRAME = Buildbook.id("textures/mark/last.png");
    private static final int INTERVAL = 5;
    /** In blocks. Farther away they are larger, so that one still sees them. */
    private static final double FAR = 24;
    private static final double LARGEST = 4;
    /** A bit larger than the block. */
    private static final float GAP = .02f;
    /** How fast they come and go, and how fast they breathe. */
    private static final double SPEED = 10;
    private static final double BREATH = 4;

    private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.BLOCK_SNIPPET).withLocation(Buildbook.id("pipeline/last_blocks")).withShaderDefine("ALPHA_CUTOUT", .01f)
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false)).build();

    /** Where they belong right now. */
    private static List<BlockPos> places = List.of();
    /** What is drawn. It stays for a moment when nothing is left. */
    private static List<BlockPos> shown = List.of();
    private static double strength;
    private static double time;
    private static int ticks;
    private static GpuBuffer vertices;
    private static GpuBuffer indices;
    private static GpuBufferSlice transform;
    private static int count;

    private LastBlocks() {}

    /** All places that are highlighted. */
    public static List<BlockPos> getPlaces() { return places; }

    static void clear() {
        places = List.of();
        shown = List.of();
        strength = 0;
        count = 0;
    }

    static void tick() {
        if (ticks++ % INTERVAL != 0) return;
        places = find();
        if (!places.isEmpty()) shown = places;
    }

    private static List<BlockPos> find() {
        var player = Minecraft.getInstance().player;
        if (!Config.LAST.get() || player == null || Selection.getActive() != null) return List.of();
        var main = find(player.getMainHandItem());
        return main.isEmpty() ? find(player.getOffhandItem()) : main;
    }

    private static List<BlockPos> find(ItemStack held) {
        var project = Session.getNotebook().getActive();
        if (held.isEmpty() || project.isArchived() || !(Progress.siteOf(project) instanceof Site.Plan plan)) return List.of();
        var material = project.find(ItemIds.of(held.getItem())).orElse(null);
        if (material == null || material.isTicked() || !material.isPlanned()) return List.of();
        long left = material.getGoal() - Progress.right(project, material).built();
        return left < 1 || left > Config.LAST_COUNT.get() ? List.of() : Sites.findOpen(plan, material.getItem());
    }

    /** Has to come before the picture is drawn, because nothing can be loaded then. */
    static void prepare(CameraRenderState camera, double seconds) {
        count = 0;
        time += seconds;
        strength += ((places.isEmpty() ? 0 : 1) - strength) * (1 - Math.exp(-seconds * SPEED));
        if (shown.isEmpty() || strength < .02) return;
        try (var memory = new ByteBufferBuilder(1 << 12)) {
            var builder = new BufferBuilder(memory, PrimitiveTopology.QUADS, DefaultVertexFormat.BLOCK);
            // The farthest first, because they can be on top of each other.
            shown.stream().sorted(Comparator.comparingDouble(it -> -it.distToCenterSqr(camera.pos))).forEach(it -> {
                var middle = Vec3.atCenterOf(it).subtract(camera.pos);
                float half = (float) ((.5 + GAP) * Math.clamp(middle.length() / FAR, 1, LARGEST));
                for (Direction side : Direction.values()) add(builder, middle.toVector3f(), side, half);
                count += Direction.values().length * 6;
            });
            try (var data = builder.buildOrThrow()) {
                var bytes = GhostMesh.plain(data.vertexBuffer(), data.drawState().format(), data.drawState().vertexCount());
                if (vertices != null) vertices.close();
                vertices = RenderSystem.getDevice().createBuffer(() -> "Buildbook last blocks", GpuBuffer.USAGE_VERTEX, bytes);
            }
        }
        indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).getBuffer(count);
        float alpha = (float) (strength * (.8 + .2 * Math.sin(time * BREATH)));
        transform = RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(RenderSystem.getModelViewStack()), new Vector4f(1, 1, 1, alpha), new Vector3f(), new Matrix4f());
        Minecraft.getInstance().getTextureManager().getTexture(FRAME);
    }

    /** A side of a cube. Only its outside can be seen. */
    private static void add(BufferBuilder builder, Vector3f middle, Direction side, float half) {
        var out = side.step();
        var up = side.getAxis() == Direction.Axis.Y ? new Vector3f(0, 0, 1) : new Vector3f(0, 1, 0);
        var right = new Vector3f(up).cross(out);
        for (int[] it : new int[][] {{-1, 1}, {-1, -1}, {1, -1}, {1, 1}}) {
            float x = middle.x + half * (out.x + right.x * it[0] + up.x * it[1]);
            float y = middle.y + half * (out.y + right.y * it[0] + up.y * it[1]);
            float z = middle.z + half * (out.z + right.z * it[0] + up.z * it[1]);
            builder.addVertex(x, y, z, -1, (it[0] + 1) / 2f, (1 - it[1]) / 2f, OverlayTexture.NO_OVERLAY, LightCoordsUtil.FULL_BRIGHT, 0, 0, 1);
        }
    }

    /** When everything else is there. */
    static void draw() {
        if (count == 0) return;
        var client = Minecraft.getInstance();
        var target = client.gameRenderer.mainRenderTarget();
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Buildbook last blocks", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
            RenderSystem.bindDefaultUniforms(pass);
            pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
            pass.setUniform("Sampler2", client.gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            var texture = client.getTextureManager().getTexture(FRAME);
            pass.setUniform("Sampler0", texture.getTextureView(), texture.getSampler());
            pass.setUniform("DynamicTransforms", transform);
            pass.setIndexBuffer(indices, RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).type());
            pass.setVertexBuffer(0, vertices.slice());
            pass.drawIndexed(count, 1, 0, 0, 0);
        }
    }
}
