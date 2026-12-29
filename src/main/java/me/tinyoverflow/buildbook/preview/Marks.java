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
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.TreeMap;
import me.tinyoverflow.bookbinder.api.selection.Selection;
import me.tinyoverflow.buildbook.Buildbook;
import me.tinyoverflow.buildbook.count.Mistake;
import me.tinyoverflow.buildbook.settings.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Small signs in the middle of blocks that are wrong, not covered by the block itself. Who looks at one learns what is wrong, see {@link MarkHud}. */
public final class Marks {
    private static final Identifier OTHER = Buildbook.id("textures/mark/other.png");
    private static final Identifier TURNED = Buildbook.id("textures/mark/turned.png");
    /** In blocks. */
    private static final double REACH = 20;
    private static final float SIZE = .5f;
    /** So much in front of the side of a block, in blocks. */
    private static final float LIFT = .01f;
    private static final int MOST = 64;
    /** A hill in the way is wrong too, but most of it cannot be seen. */
    private static final int TRIES = 4000;
    private static final int INTERVAL = 4;
    private static final double SPEED = 14;

    private static final RenderPipeline VISIBLE = pipeline("mark", CompareOp.GREATER_THAN_OR_EQUAL);
    private static final RenderPipeline THROUGH = pipeline("mark_through", CompareOp.ALWAYS_PASS);

    private static final class Mark {
        private Mistake mistake;
        private Direction side;
        private boolean gone;
        private double size;
    }

    private static final Map<BlockPos, Mark> MARKS = new HashMap<>();
    private static GpuBuffer quad;
    private static BlockPos looked;
    private static int ticks;

    private Marks() {}

    private static RenderPipeline pipeline(String name, CompareOp depth) {
        return RenderPipeline.builder(RenderPipelines.BLOCK_SNIPPET).withLocation(Buildbook.id("pipeline/" + name)).withShaderDefine("ALPHA_CUTOUT", .5f)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).withDepthStencilState(new DepthStencilState(depth, true)).build();
    }

    /** The block whose sign the player looks at, or null. */
    static BlockPos getPlace() { return looked; }

    /** What is wrong with the block whose sign the player looks at, or null. */
    public static Mistake getLooked() {
        var mark = looked == null ? null : MARKS.get(looked);
        return mark == null || mark.gone ? null : mark.mistake;
    }

    /** How many signs there are. */
    public static int count() { return (int) MARKS.values().stream().filter(it -> !it.gone).count(); }

    static void clear() {
        MARKS.clear();
        looked = null;
    }

    static void tick(Collection<Ghost> ghosts) {
        if (ticks++ % INTERVAL != 0) return;
        var client = Minecraft.getInstance();
        var found = new HashMap<BlockPos, Mistake>();
        // The camera is free while the player selects something.
        if (Config.MARKS.get() != Config.Mark.OFF && Selection.getActive() == null) find(ghosts, client.level, client.gameRenderer.mainCamera().position(), found);
        MARKS.forEach((pos, mark) -> mark.gone = !found.containsKey(pos));
        found.forEach((pos, mistake) -> {
            var mark = MARKS.computeIfAbsent(pos, it -> new Mark());
            mark.mistake = mistake;
        });
    }

    /** The nearest ones that are not covered on all sides. */
    private static void find(Collection<Ghost> ghosts, ClientLevel level, Vec3 eye, Map<BlockPos, Mistake> found) {
        // By distance, and then by place, so that two are never the same.
        var near = new TreeMap<Long, Ghost>();
        var middle = BlockPos.containing(eye);
        for (Ghost ghost : ghosts) {
            ghost.forWrong(eye, REACH, pos -> {
                double distance = pos.distToCenterSqr(eye);
                if (distance > REACH * REACH) return;
                near.put((long) (distance * 16) << 18 | pos.getX() - middle.getX() + 32L << 12 | pos.getY() - middle.getY() + 32L << 6 | pos.getZ() - middle.getZ() + 32L, ghost);
                if (near.size() > TRIES) near.pollLastEntry();
            });
        }
        for (var it : near.entrySet()) {
            if (found.size() == MOST) return;
            long key = it.getKey();
            var pos = middle.offset((int) (key >> 12 & 63) - 32, (int) (key >> 6 & 63) - 32, (int) (key & 63) - 32);
            if (Config.MARKS.get() != Config.Mark.THROUGH && side(level, pos, eye, null) == null) continue;
            var mistake = Mistake.of(level.getBlockState(pos), it.getValue().getWanted(pos));
            if (mistake != null) found.put(pos, mistake);
        }
    }

    /** The uncovered side that is best to see from here, null if there is none. The one from before wins if it is close. */
    private static Direction side(ClientLevel level, BlockPos pos, Vec3 eye, Direction before) {
        var way = eye.subtract(Vec3.atCenterOf(pos));
        Direction best = null;
        double most = 0;
        for (Direction it : Direction.values()) {
            double front = way.x * it.getStepX() + way.y * it.getStepY() + way.z * it.getStepZ() - .5;
            double seen = front + (it == before ? .3 : 0);
            // From inside of the block there is nothing in front of the sign.
            if (front <= .02 || seen <= most || level.getBlockState(pos.relative(it)).isSolidRender()) continue;
            most = seen;
            best = it;
        }
        return best;
    }

    /**
     * Moves everything along the line of sight onto a side of the block. It looks the same as before, but only what is
     * in front of the block can cover it, and not the block itself.
     *
     * @param eye from where it is seen, and like the middle of the block relative to the camera
     */
    private static Matrix4f onto(Direction side, Vector3f middle, Vector3f eye) {
        var n = side.step();
        float plane = n.dot(middle) + .5f + LIFT;
        float front = n.dot(eye);
        float c = front - plane;
        return new Matrix4f(
            c - eye.x * n.x, -eye.y * n.x, -eye.z * n.x, -n.x,
            -eye.x * n.y, c - eye.y * n.y, -eye.z * n.y, -n.y,
            -eye.x * n.z, -eye.y * n.z, c - eye.z * n.z, -n.z,
            eye.x * plane, eye.y * plane, eye.z * plane, front);
    }

    /** Whether another block is in front of it. */
    private static boolean isCovered(Minecraft client, Vec3 eye, BlockPos pos) {
        var hit = client.level.clip(new ClipContext(eye, Vec3.atCenterOf(pos), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, client.player));
        return hit.getType() != HitResult.Type.MISS && !hit.getBlockPos().equals(pos);
    }

    static void draw(CameraRenderState camera, double seconds) {
        looked = null;
        var client = Minecraft.getInstance();
        if (MARKS.isEmpty() || client.level == null) return;
        boolean through = Config.MARKS.get() == Config.Mark.THROUGH;
        double part = 1 - Math.exp(-seconds * SPEED);
        var forward = new Vec3(client.gameRenderer.mainCamera().forwardVector());
        double nearest = Double.MAX_VALUE;
        for (var entry : MARKS.entrySet()) {
            var pos = entry.getKey();
            var mark = entry.getValue();
            mark.side = side(client.level, pos, camera.pos, mark.side);
            var way = Vec3.atCenterOf(pos).subtract(camera.pos);
            double along = way.dot(forward);
            // It has to be in the middle of the screen.
            if (mark.gone || along <= 0 || along >= nearest || way.subtract(forward.scale(along)).length() > SIZE * .5 * Math.max(1, mark.size)) continue;
            if (!through && isCovered(client, camera.pos, pos)) continue;
            nearest = along;
            looked = pos;
        }
        MARKS.values().removeIf(it -> it.gone && it.size < .05);
        var transforms = new ArrayList<Map.Entry<Identifier, GpuBufferSlice>>();
        var white = new Vector4f(1, 1, 1, 1);
        // The farthest first, because they can be on top of each other.
        var eye = View.eye(client, camera).toVector3f();
        MARKS.entrySet().stream().sorted(Comparator.comparingDouble(it -> -it.getKey().distToCenterSqr(camera.pos))).forEach(it -> {
            var mark = it.getValue();
            mark.size += ((mark.gone ? 0 : it.getKey().equals(looked) ? 1.25 : 1) - mark.size) * part;
            var middle = Vec3.atCenterOf(it.getKey()).subtract(camera.pos).toVector3f();
            var view = new Matrix4f(RenderSystem.getModelViewStack());
            if (!through && mark.side != null) view.mul(onto(mark.side, middle, eye));
            view.translate(middle).rotate(camera.orientation).scale((float) mark.size * SIZE);
            transforms.add(Map.entry(mark.mistake.turned() ? TURNED : OTHER, RenderSystem.getDynamicUniforms().writeTransform(view, white, new Vector3f(), new Matrix4f())));
        });
        if (transforms.isEmpty()) return;
        if (quad == null) quad = quad();
        var indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        var indexBuffer = indices.getBuffer(6);
        // They can be loaded only now, and that has to be over before anything is drawn.
        var textures = Map.of(OTHER, client.getTextureManager().getTexture(OTHER), TURNED, client.getTextureManager().getTexture(TURNED));
        var target = client.gameRenderer.mainRenderTarget();
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Buildbook marks", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(through ? THROUGH : VISIBLE));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("Sampler2", client.gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.setIndexBuffer(indexBuffer, indices.type());
            pass.setVertexBuffer(0, quad.slice());
            for (var it : transforms) {
                var texture = textures.get(it.getKey());
                pass.setUniform("Sampler0", texture.getTextureView(), texture.getSampler());
                pass.setUniform("DynamicTransforms", it.getValue());
                pass.drawIndexed(6, 1, 0, 0, 0);
            }
        }
    }

    /** One block wide, and it looks at the camera. */
    private static GpuBuffer quad() {
        try (var memory = new ByteBufferBuilder(1 << 10)) {
            var builder = new BufferBuilder(memory, PrimitiveTopology.QUADS, DefaultVertexFormat.BLOCK);
            float[][] corners = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
            for (float[] it : corners) builder.addVertex(it[0] - .5f, .5f - it[1], 0, -1, it[0], it[1], OverlayTexture.NO_OVERLAY, LightCoordsUtil.FULL_BRIGHT, 0, 0, 1);
            try (var data = builder.buildOrThrow()) {
                var vertices = GhostMesh.plain(data.vertexBuffer(), data.drawState().format(), data.drawState().vertexCount());
                return RenderSystem.getDevice().createBuffer(() -> "Buildbook mark", GpuBuffer.USAGE_VERTEX, vertices);
            }
        }
    }
}
