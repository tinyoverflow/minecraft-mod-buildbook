package me.tinyoverflow.buildbook.preview;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import me.tinyoverflow.bookbinder.api.selection.BlockBox;
import me.tinyoverflow.buildbook.count.Misfit;
import me.tinyoverflow.buildbook.schematic.Layers;
import me.tinyoverflow.buildbook.schematic.Layout;
import me.tinyoverflow.buildbook.schematic.Schematic;
import me.tinyoverflow.buildbook.settings.Config;
import me.tinyoverflow.buildbook.site.Fittings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3d;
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

    private final Schematic schematic;
    private final ClientLevel level;
    private final Map<Long, BitSet> built = new ConcurrentHashMap<>();
    /** Placed, but the wrong way around, or another block. */
    private final Map<Long, BitSet> wrong = new ConcurrentHashMap<>();
    private boolean marking = Config.GHOST_WRONG.get();
    private final GhostMeshes meshes;
    private byte[] looks;
    private Map<BlockPos, Misfit> misfits = Map.of();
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
        looks = new byte[schematic.getFittings().size()];
        meshes = new GhostMeshes(schematic, level);
    }

    Schematic getSchematic() { return schematic; }
    ClientLevel getLevel() { return level; }
    Layout getLayout() { return layout; }
    /** Whether all faces are there. */
    boolean isReady() { return meshes.isReady(); }

    void setLayout(Layout layout) {
        if (layout.equals(this.layout)) return;
        this.layout = layout;
        BlockBox now = layout.localBox();
        if (!now.equals(box)) {
            // The faces next to a cut change too.
            for (long it : schematic.getSections()) if (box == null || !inside(box, it).equals(inside(now, it))) meshes.renew(it);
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
            if (bottom + 15 >= low && bottom <= high + 1 || layers.hasOthers(it) || this.layers.hasOthers(it)) meshes.renew(it);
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
        if (known == null ? !turned.isEmpty() : !known.equals(turned)) meshes.renew(section);
        var before = built.put(section, done);
        if (before == null ? !done.isEmpty() : !before.equals(done)) touch(section);
    }

    /** How frames, paintings, armor stands and texts on signs are shown, see {@link Fittings}. The array must not change anymore. */
    void setLooks(byte[] looks) {
        // The file was changed in between.
        if (looks == this.looks || looks.length != this.looks.length) return;
        for (int i = 0; i < looks.length; i++) if (looks[i] != this.looks[i]) meshes.renew(SectionPos.asLong(schematic.getFittings().get(i).pos()));
        this.looks = looks;
    }

    /** What is wrong with them, with the position in the world. */
    void setMisfits(Map<BlockPos, Misfit> misfits) { this.misfits = misfits; }

    void forMisfits(BiConsumer<BlockPos, Misfit> action) {
        if (layout != null) misfits.forEach((pos, it) -> {
            if (isInside(layout.localX(pos.getX(), pos.getZ()), layout.localY(pos.getY()), layout.localZ(pos.getX(), pos.getZ()))) action.accept(pos, it);
        });
    }

    private boolean isInside(int x, int y, int z) { return box.contains(x, y, z) && (top == Layers.ALL || layers.of(x, y, z) <= top); }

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
                if (!isInside(x, y, z)) continue;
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
            if (schematic.getSections().contains(next)) meshes.renew(next);
        }
    }

    /** Collects what is finished, and starts with what is next to the camera. */
    private void work(Vec3 camera) {
        if (marking != Config.GHOST_WRONG.get()) {
            marking = !marking;
            wrong.forEach((section, turned) -> {
                if (!turned.isEmpty()) meshes.renew(section);
            });
            for (int i = 0; i < looks.length; i++) if (looks[i] == Fittings.WRONG) meshes.renew(SectionPos.asLong(schematic.getFittings().get(i).pos()));
        }
        var blocks = new GhostBlocks(schematic, box, built, marking ? wrong : Map.of(), layers, top, marking ? looks : withoutWrong(), level, BlockPos.containing(camera), null);
        meshes.work(blocks, section -> center(section).distanceSquared(camera.x, camera.y, camera.z));
    }

    private byte[] withoutWrong() {
        byte[] plain = looks.clone();
        for (int i = 0; i < plain.length; i++) if (plain[i] == Fittings.WRONG) plain[i] = Fittings.SHOWN;
        return plain;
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
        // Everything is relative to the camera, but not turned yet. So the fog is right too.
        var eye = new Vector3d(camera.x - middle.x, camera.y - middle.y, camera.z - middle.z).rotateY(-angle).add(schematic.getWidth() / 2.0, schematic.getHeight() / 2.0, schematic.getDepth() / 2.0);
        var view = new Matrix4f(RenderSystem.getModelViewStack()).rotateY((float) angle);
        var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        meshes.draw(target.getColorTextureView(), target.getDepthTextureView(), Minecraft.getInstance().gameRenderer.lightmap(), view, new Vector4f(.88f, .96f, 1, alpha), eye, section -> {
            var at = center(section);
            return frustum.isVisible(new AABB(at.x - SECTION, at.y - SECTION, at.z - SECTION, at.x + SECTION, at.y + SECTION, at.z + SECTION));
        });
    }

    @Override
    public void close() { meshes.close(); }
}
