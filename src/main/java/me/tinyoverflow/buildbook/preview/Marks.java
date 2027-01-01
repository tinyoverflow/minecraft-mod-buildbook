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
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.TreeMap;
import java.util.function.ToDoubleFunction;
import me.tinyoverflow.bookbinder.api.selection.Selection;
import me.tinyoverflow.buildbook.Buildbook;
import me.tinyoverflow.buildbook.count.Mistake;
import me.tinyoverflow.buildbook.count.Problem;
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
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Small signs in the middle of blocks that are wrong, not covered by the block itself. Who looks at one learns what is wrong, see {@link MarkHud}. */
public final class Marks {
    private static final Identifier OTHER = Buildbook.id("textures/mark/other.png");
    private static final Identifier TURNED = Buildbook.id("textures/mark/turned.png");
    private static final Identifier TUNED = Buildbook.id("textures/mark/tuned.png");
    /** In blocks. */
    private static final double REACH = 20;
    private static final float SIZE = .5f;
    private static final int MOST = 64;
    /** A hill in the way is wrong too, but most of it cannot be seen. */
    private static final int TRIES = 4000;
    private static final int INTERVAL = 4;
    private static final double SPEED = 14;

    private static final RenderPipeline VISIBLE = pipeline("mark", CompareOp.GREATER_THAN_OR_EQUAL);
    private static final RenderPipeline THROUGH = pipeline("mark_through", CompareOp.ALWAYS_PASS);

    private static final class Mark {
        private Problem problem;
        private boolean gone;
        private double size;
    }

    private static final Map<BlockPos, Mark> MARKS = new HashMap<>();
    /** Of the whole sign, one block wide. */
    private static final List<Vector2f> CORNERS = List.of(new Vector2f(-.5f, .5f), new Vector2f(-.5f, -.5f), new Vector2f(.5f, -.5f), new Vector2f(.5f, .5f));

    /**
     * What is seen of a sign through one side of its block.
     *
     * @param first of its vertices
     * @param tinted for behind glass
     */
    private record Part(Identifier texture, int first, int indices, GpuBufferSlice plain, GpuBufferSlice tinted) {}

    /** What is drawn in this picture. */
    private static final List<Part> PARTS = new ArrayList<>();
    private static GpuBuffer vertices;
    private static GpuBuffer indices;
    private static BlockPos looked;
    private static int ticks;

    private Marks() {}

    /** It lies on the side of a block, a bit more in front of it than the schematic. */
    private static RenderPipeline pipeline(String name, CompareOp depth) {
        return RenderPipeline.builder(RenderPipelines.BLOCK_SNIPPET).withLocation(Buildbook.id("pipeline/" + name)).withShaderDefine("ALPHA_CUTOUT", .5f)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).withDepthStencilState(new DepthStencilState(depth, true, 2, 30)).build();
    }

    /** The block whose sign the player looks at, or null. */
    static BlockPos getPlace() { return looked; }

    /** What is wrong at the sign the player looks at, or null. */
    public static Problem getProblem() {
        var mark = looked == null ? null : MARKS.get(looked);
        return mark == null || mark.gone ? null : mark.problem;
    }

    /** What was wrong at a place until now, or null. */
    static Problem getLast(BlockPos pos) {
        var mark = MARKS.get(pos);
        return mark == null ? null : mark.problem;
    }

    /** Note blocks are faster than the others, so that the player does not miss the right note. */
    private static void tune() {
        MARKS.forEach((pos, mark) -> {
            if (!(mark.problem instanceof Mistake it) || it.getTuning() == null) return;
            var now = Tuner.see(pos);
            if (now.getBlock() != it.wanted().getBlock()) return;
            mark.problem = it.withNote(now);
            if (it.withNote(now).getTuning().getClicks() == 0) mark.gone = true;
        });
    }

    /** Like above, but null if it is not about a block. */
    public static Mistake getLooked() { return getProblem() instanceof Mistake it ? it : null; }

    /** How many signs there are. */
    public static int count() { return (int) MARKS.values().stream().filter(it -> !it.gone).count(); }

    static void clear() {
        MARKS.clear();
        Tuner.clear();
        PARTS.clear();
        looked = null;
    }

    static void tick(Collection<Ghost> ghosts) {
        if (ticks++ % INTERVAL != 0) return;
        var client = Minecraft.getInstance();
        var found = new HashMap<BlockPos, Problem>();
        // The camera is free while the player selects something.
        if (Config.MARKS.get() != Config.Mark.OFF && Selection.getActive() == null) find(ghosts, client.level, client.gameRenderer.mainCamera().position(), found);
        MARKS.forEach((pos, mark) -> mark.gone = !found.containsKey(pos));
        found.forEach((pos, problem) -> {
            var mark = MARKS.computeIfAbsent(pos, it -> new Mark());
            mark.problem = problem;
        });
    }

    /** The nearest ones that are not covered on all sides. */
    private static void find(Collection<Ghost> ghosts, ClientLevel level, Vec3 eye, Map<BlockPos, Problem> found) {
        for (Ghost ghost : ghosts) ghost.forMisfits((pos, it) -> {
            if (found.size() < MOST / 2 && pos.distToCenterSqr(eye) <= REACH * REACH && (Config.MARKS.get() == Config.Mark.THROUGH || !isEnclosed(level, pos, eye))) found.put(pos, it);
        });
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
            if (Config.MARKS.get() != Config.Mark.THROUGH && isEnclosed(level, pos, eye)) continue;
            var mistake = Mistake.of(Tuner.see(pos), it.getValue().getWanted(pos));
            if (mistake != null) found.put(pos, mistake);
        }
    }

    /** Whether there is something in front of all sides that point to the eyes. */
    private static boolean isEnclosed(ClientLevel level, BlockPos pos, Vec3 eye) {
        for (Direction it : Direction.values()) {
            if (front(it, pos, eye) > 0 && !isShut(level, pos, it)) return false;
        }
        return true;
    }

    /** Whether the block next to that side covers all of it. */
    private static boolean isShut(ClientLevel level, BlockPos pos, Direction side) {
        return level.getBlockState(pos.relative(side)).isSolidRender();
    }

    /** How far the eyes are in front of a side of a block. */
    private static double front(Direction side, BlockPos pos, Vec3 eye) {
        var way = eye.subtract(Vec3.atCenterOf(pos));
        return way.x * side.getStepX() + way.y * side.getStepY() + way.z * side.getStepZ() - .5;
    }

    /**
     * Moves everything along the line of sight onto a side of the block. It looks the same as before, but only what is
     * in front of the block can cover it, and not the block itself.
     *
     * @param eye from where it is seen, and like the middle of the block relative to the camera
     */
    private static Matrix4f onto(Direction side, Vector3f middle, Vector3f eye) {
        var n = side.step();
        float plane = n.dot(middle) + .5f;
        float front = n.dot(eye);
        float c = front - plane;
        return new Matrix4f(
            c - eye.x * n.x, -eye.y * n.x, -eye.z * n.x, -n.x,
            -eye.x * n.y, c - eye.y * n.y, -eye.z * n.y, -n.y,
            -eye.x * n.z, -eye.y * n.z, c - eye.z * n.z, -n.z,
            eye.x * plane, eye.y * plane, eye.z * plane, front);
    }

    /**
     * The part of the sign that is seen through a side of the block. Without that it would be in front of the blocks next to it.
     *
     * @param place from the sign to where it is relative to the camera
     */
    private static List<Vector2f> cut(Direction side, Vector3f middle, Vector3f eye, Matrix4f place) {
        var n = side.step();
        var corners = CORNERS;
        // Everything on the side itself is that far away.
        float depth = n.dot(middle) + .5f - n.dot(eye);
        for (Direction edge : Direction.values()) {
            if (edge.getAxis() == side.getAxis()) continue;
            var out = edge.step();
            float limit = (out.dot(middle) + .5f - out.dot(eye)) / depth;
            corners = cut(corners, it -> {
                var way = place.transformPosition(new Vector3f(it.x, it.y, 0)).sub(eye);
                return limit * n.dot(way) - out.dot(way);
            });
            if (corners.isEmpty()) break;
        }
        return corners;
    }

    /** What is left where the function is not negative. */
    private static List<Vector2f> cut(List<Vector2f> corners, ToDoubleFunction<Vector2f> inside) {
        var left = new ArrayList<Vector2f>();
        for (int i = 0; i < corners.size(); i++) {
            var from = corners.get(i);
            var to = corners.get((i + 1) % corners.size());
            double a = inside.applyAsDouble(from);
            double b = inside.applyAsDouble(to);
            if (a >= 0) left.add(from);
            if (a >= 0 != b >= 0) left.add(new Vector2f(from).lerp(to, (float) (a / (a - b))));
        }
        return left.size() < 3 ? List.of() : left;
    }

    /** Has to come before the picture is drawn, because nothing can be loaded then. */
    static void prepare(CameraRenderState camera, double seconds) {
        looked = null;
        PARTS.clear();
        var client = Minecraft.getInstance();
        if (MARKS.isEmpty() || client.level == null) return;
        tune();
        boolean through = Config.MARKS.get() == Config.Mark.THROUGH;
        double part = 1 - Math.exp(-seconds * SPEED);
        var forward = new Vec3(client.gameRenderer.mainCamera().forwardVector());
        double nearest = Double.MAX_VALUE;
        for (var entry : MARKS.entrySet()) {
            var pos = entry.getKey();
            var mark = entry.getValue();
            var way = Vec3.atCenterOf(pos).subtract(camera.pos);
            double along = way.dot(forward);
            // It has to be in the middle of the screen.
            if (mark.gone || along <= 0 || along >= nearest || way.subtract(forward.scale(along)).length() > SIZE * .5 * Math.max(1, mark.size)) continue;
            if (!through && Sight.of(client.level, camera.pos, pos).isCovered()) continue;
            nearest = along;
            looked = pos;
        }
        MARKS.values().removeIf(it -> it.gone && it.size < .05);
        var eye = View.eye(client, camera).toVector3f();
        try (var memory = new ByteBufferBuilder(1 << 12)) {
            var builder = new BufferBuilder(memory, PrimitiveTopology.QUADS, DefaultVertexFormat.BLOCK);
            // The farthest first, because they can be on top of each other.
            MARKS.entrySet().stream().sorted(Comparator.comparingDouble(it -> -it.getKey().distToCenterSqr(camera.pos))).forEach(it -> {
                var pos = it.getKey();
                var mark = it.getValue();
                mark.size += ((mark.gone ? 0 : pos.equals(looked) ? 1.25 : 1) - mark.size) * part;
                var middle = Vec3.atCenterOf(pos).subtract(camera.pos).toVector3f();
                var place = new Matrix4f().translate(middle).rotate(camera.orientation).scale((float) mark.size * SIZE);
                var texture = texture(mark.problem);
                var tint = through ? new Vector4f(1) : Sight.of(client.level, camera.pos, pos).getTint();
                boolean inside = true;
                if (!through) for (Direction side : Direction.values()) {
                    if (front(side, pos, camera.pos.add(eye.x, eye.y, eye.z)) <= .02) continue;
                    inside = false;
                    // Otherwise a thin line of the sign would be seen where two blocks touch.
                    if (isShut(client.level, pos, side)) continue;
                    add(builder, cut(side, middle, eye, place), texture, onto(side, middle, eye).mul(place), tint);
                }
                // From inside of the block there is nothing in front of the sign.
                if (inside) add(builder, CORNERS, texture, place, tint);
            });
            if (PARTS.isEmpty()) return;
            try (var data = builder.buildOrThrow()) {
                var bytes = GhostMesh.plain(data.vertexBuffer(), data.drawState().format(), data.drawState().vertexCount());
                if (vertices != null) vertices.close();
                vertices = RenderSystem.getDevice().createBuffer(() -> "Buildbook marks", GpuBuffer.USAGE_VERTEX, bytes);
            }
        }
        indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).getBuffer(PARTS.stream().mapToInt(Part::indices).max().orElse(6));
        for (var it : List.of(OTHER, TURNED, TUNED)) client.getTextureManager().getTexture(it);
    }

    private static Identifier texture(Problem problem) {
        if (problem instanceof Mistake it && it.getTuning() != null) return TUNED;
        return problem.turned() ? TURNED : OTHER;
    }

    private static void add(BufferBuilder builder, List<Vector2f> corners, Identifier texture, Matrix4f place, Vector4f tint) {
        if (corners.isEmpty()) return;
        int first = PARTS.isEmpty() ? 0 : PARTS.getLast().first + PARTS.getLast().indices / 6 * 4;
        int count = 0;
        // Around the first corner. The last one can be a triangle.
        for (int i = 1; i < corners.size() - 1; i += 2) {
            int last = Math.min(i + 2, corners.size() - 1);
            for (var it : List.of(corners.getFirst(), corners.get(i), corners.get(i + 1), corners.get(last)))
                builder.addVertex(it.x, it.y, 0, -1, it.x + .5f, .5f - it.y, OverlayTexture.NO_OVERLAY, LightCoordsUtil.FULL_BRIGHT, 0, 0, 1);
            count++;
        }
        var view = new Matrix4f(RenderSystem.getModelViewStack()).mul(place);
        PARTS.add(new Part(texture, first, count * 6, transform(view, new Vector4f(1)), transform(view, tint)));
    }

    private static GpuBufferSlice transform(Matrix4f view, Vector4f color) {
        return RenderSystem.getDynamicUniforms().writeTransform(view, color, new Vector3f(), new Matrix4f());
    }

    /** While the solid blocks are drawn. Glass and water come later and lie above it. */
    public static void drawSolid(RenderPass pass) {
        if (Config.MARKS.get() == Config.Mark.VISIBLE && !Shaders.areActive()) draw(pass, false);
    }

    /** When everything else is there. */
    static void drawLast() {
        boolean through = Config.MARKS.get() == Config.Mark.THROUGH;
        if (PARTS.isEmpty() || !through && !Shaders.areActive()) return;
        var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        // First what is behind glass, and then what is in front of it.
        var behind = through ? null : Shaders.getSolidDepth();
        if (behind != null) drawOn(target.getColorTextureView(), behind, true);
        drawOn(target.getColorTextureView(), target.getDepthTextureView(), false);
    }

    private static void drawOn(GpuTextureView color, GpuTextureView depth, boolean tinted) {
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Buildbook marks", color, Optional.empty(), depth, OptionalDouble.empty())) {
            RenderSystem.bindDefaultUniforms(pass);
            draw(pass, tinted);
        }
    }

    private static void draw(RenderPass pass, boolean tinted) {
        if (PARTS.isEmpty()) return;
        var client = Minecraft.getInstance();
        pass.setPipeline(RenderSystem.getCompiledPipeline(Config.MARKS.get() == Config.Mark.THROUGH ? THROUGH : VISIBLE));
        pass.setUniform("Sampler2", client.gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
        pass.setIndexBuffer(indices, RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).type());
        pass.setVertexBuffer(0, vertices.slice());
        for (var it : PARTS) {
            var texture = client.getTextureManager().getTexture(it.texture);
            pass.setUniform("Sampler0", texture.getTextureView(), texture.getSampler());
            pass.setUniform("DynamicTransforms", tinted ? it.tinted : it.plain);
            pass.drawIndexed(it.indices, 1, 0, it.first, 0);
        }
    }
}
