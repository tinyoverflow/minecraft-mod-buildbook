package me.tinyoverflow.buildbook.site;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import me.tinyoverflow.buildbook.core.Handle;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoPrimitives;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.BlockAndLightGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/** The handles of a building site: a knot with an arrow along each edge at the corners, and a plate on each side. */
final class Fittings {
    private static final int GLOW = 0xb4ffcf;
    /** Blocks for each unit of Blockbench. */
    private static final double PIXEL = 1 / 16.0;
    /** Up to here a handle always has the same size, further away it grows a little, but still looks smaller. */
    private static final double NEAR = 10;

    /** 0 is untouched, 1 is below the mouse. */
    private final Map<Handle, Double> glowing = new HashMap<>();
    private final Map<Handle, HandleModel.Player> players = new HashMap<>();
    /** Its corner is at 0, 0, 0, and the box goes to the east, down and to the south from there. */
    private final HandleModel corner = HandleModel.load("corner");
    /** It lies on the ground at 0, 0, 0, and its upper side is outside. */
    private final HandleModel side = HandleModel.load("side");
    /** What the player pulls at, or did until a moment ago. */
    private Handle focused;
    /** Seconds since the click. */
    private double age;
    /** From 0 to 1, how much of the focus can be seen. */
    private double focus;

    /** Sends a wave over the whole side, or along the edges of a corner. */
    void focus(Handle handle) {
        focused = handle;
        age = 0;
        focus = 1;
    }

    private static double pick(int side, double min, double max) {
        return side < 0 ? min : side > 0 ? max : (min + max) / 2;
    }

    static Vec3 place(Handle handle, AABB box) {
        return new Vec3(pick(handle.x(), box.minX, box.maxX), pick(handle.y(), box.minY, box.maxY), pick(handle.z(), box.minZ, box.maxZ));
    }

    /** 1 is the usual size. On a thin box there is less room. */
    private static double size(Handle handle, AABB box, Vec3 eye) {
        double room = Double.MAX_VALUE;
        if (handle.isCorner() || handle.x() == 0) room = Math.min(room, box.getXsize());
        if (handle.isCorner() || handle.y() == 0) room = Math.min(room, box.getYsize());
        if (handle.isCorner() || handle.z() == 0) room = Math.min(room, box.getZsize());
        return Math.min(Math.max(1, Math.sqrt(place(handle, box).distanceTo(eye) / NEAR)), room);
    }

    /** The handle the player looks at, null if there is none. */
    static Handle find(AABB box, Sight sight) {
        Handle best = null;
        double least = Double.MAX_VALUE;
        for (Handle handle : Handle.ALL) {
            Vec3 place = place(handle, box);
            double miss = sight.miss(place);
            if (miss < Math.max(size(handle, box, sight.eye()) * .4 / place.distanceTo(sight.eye()), .02) && miss < least) {
                least = miss;
                best = handle;
            }
        }
        return best;
    }

    /**
     * @param active the handle below the mouse or in the hand, null if there is none
     * @param held whether it is in the hand
     * @param sees whether nothing is between the player and a place
     */
    void draw(AABB box, Handle active, boolean held, Vec3 eye, Predicate<Vec3> sees, BlockAndLightGetter level, double seconds) {
        for (Handle handle : Handle.ALL) {
            double goal = handle.equals(active) ? 1 : 0;
            double glow = glowing.merge(handle, goal, (now, it) -> now + (goal - now) * (1 - Math.exp(-seconds * 16)));
            if (glow > .02) drawSides(box, handle, glow);
            Vec3 at = place(handle, box);
            double size = size(handle, box, eye);
            var look = handle.isCorner() ? corner : side;
            var pose = players.computeIfAbsent(handle, it -> new HandleModel.Player(look)).play(handle.equals(active), seconds);
            draw(look, pose, handle, box, at, eye, size * PIXEL, glow, light(level, at, glow), isHidden(handle, at, size, sees));
        }
        if (focused == null) return;
        age += seconds;
        // After a short click the wave still reaches the edge.
        if (age > Wave.SECONDS && !(held && focused.equals(active))) focus -= seconds * 5;
        if (focus <= 0) focused = null;
        else if (focused.isCorner()) drawEdges(focused, box.inflate(.01), Math.min(age / Wave.SECONDS, 1), focus);
        else new Wave(focused, box, eye, age, focus).draw();
    }

    /** Whether a part of it is behind something. */
    private static boolean isHidden(Handle handle, Vec3 at, double size, Predicate<Vec3> sees) {
        if (!handle.isCorner()) {
            for (int u = -1; u <= 1; u += 2) for (int v = -1; v <= 1; v += 2) {
                Vec3 end = new Vec3(handle.x() == 0 ? .2 * u : .08 * handle.x(), handle.y() == 0 ? .2 * v : .08 * handle.y(), handle.z() != 0 ? .08 * handle.z() : handle.x() == 0 ? .2 * v : .2 * u);
                if (!sees.test(at.add(end.scale(size)))) return true;
            }
            return false;
        }
        for (int x = -1; x <= 1; x += 2) for (int y = -1; y <= 1; y += 2) for (int z = -1; z <= 1; z += 2) {
            // The arrows go inwards.
            Vec3 end = new Vec3(x == handle.x() ? .2 * x : .65 * x, y == handle.y() ? .2 * y : .65 * y, z == handle.z() ? .2 * z : .65 * z);
            if (!sees.test(at.add(end.scale(size)))) return true;
        }
        return false;
    }

    /** The brightest place around it, because the one inside of the ground is dark. Never too dark to find it at night. */
    private static int light(BlockAndLightGetter level, Vec3 at, double glow) {
        int light = LightCoordsUtil.pack(10, 0);
        for (double x : new double[] {-.5, .5}) for (double y : new double[] {-.5, .5}) for (double z : new double[] {-.5, .5}) {
            light = LightCoordsUtil.max(light, LightCoordsUtil.getLightCoords(level, BlockPos.containing(at.add(x, y, z))));
        }
        return LightCoordsUtil.max(light, LightCoordsUtil.pack((int) (15 * glow), 0));
    }

    /** The sides that would move. */
    private static void drawSides(AABB box, Handle handle, double glow) {
        var style = GizmoStyle.fill(ARGB.color((int) (70 * glow), GLOW));
        AABB outside = box.inflate(.02);
        for (Direction side : Direction.values()) {
            if (side.getStepX() * handle.x() + side.getStepY() * handle.y() + side.getStepZ() * handle.z() > 0) Gizmos.rect(outside.getMinPosition(), outside.getMaxPosition(), side, style);
        }
    }

    /** From the directions of the model to those of the world. */
    private static Vector3d turn(Handle handle, Vector3d it) {
        if (handle.isCorner()) return it.mul(-handle.x(), handle.y(), -handle.z());
        if (handle.x() != 0) return it.set(it.y * handle.x(), -it.z, it.x);
        return handle.y() != 0 ? it.mul(1, handle.y(), 1) : it.set(it.x, -it.z, it.y * handle.z());
    }

    /** @param pixel blocks for each unit of the model */
    private static void draw(HandleModel look, AnimatedModel.Pose pose, Handle handle, AABB box, Vec3 at, Vec3 eye, double pixel, double glow, int light, boolean hidden) {
        var model = look.model();
        var moves = model.move(pose);
        List<Vector3d[]> placed = new ArrayList<>();
        for (var face : model.faces()) {
            var points = new Vector3d[4];
            for (int i = 0; i < 4; i++) points[i] = face.bone() < 0 ? new Vector3d(face.points()[i]) : moves[face.bone()].transformPosition(new Vector3d(face.points()[i]));
            placed.add(points);
        }
        if (handle.isCorner()) shorten(model, placed, new double[] {box.getXsize() * .48 / pixel, box.getYsize() * .48 / pixel, box.getZsize() * .48 / pixel});
        // Mirrored for some of them, then the other side of a face is outside.
        boolean mirrored = turn(handle, new Vector3d(1, 0, 0)).cross(turn(handle, new Vector3d(0, 1, 0))).dot(turn(handle, new Vector3d(0, 0, 1))) < 0;
        for (int i = 0; i < placed.size(); i++) {
            var face = model.faces().get(i);
            var points = new Vec3[4];
            for (int k = 0; k < 4; k++) {
                var it = turn(handle, placed.get(i)[k]);
                points[k] = at.add(it.x * pixel, it.y * pixel, it.z * pixel);
            }
            Vec3 normal = points[2].subtract(points[0]).cross(points[1].subtract(points[0]));
            // For example if an animation makes it flat.
            if (normal.lengthSqr() < 1e-12) continue;
            normal = normal.normalize();
            if (mirrored != (face.bone() >= 0 && moves[face.bone()].determinant() < 0)) normal = normal.reverse();
            if (eye.subtract(points[0]).dot(normal) <= 0) continue;
            // As bright as Minecraft makes the sides of a block.
            int shade = (int) (255 * (normal.x * normal.x * .6 + normal.y * normal.y * (normal.y > 0 ? 1 : .5) + normal.z * normal.z * .8));
            int color = ARGB.color(shade, shade, shade);
            var corners = new Shapes.Corners(points, face.u(), face.v());
            var texture = look.textures().get(face.texture());
            Shapes.add(corners, texture, color, light, glow * .15);
            if (hidden) Shapes.addGhost(corners, texture, color, .35 + .3 * glow);
        }
    }

    /** On a short edge, each group that is too long for it moves back, so it never meets the one from the other end. What would come out behind the corner stays inside. */
    private static void shorten(AnimatedModel model, List<Vector3d[]> faces, double[] room) {
        for (int axis = 0; axis < 3; axis++) {
            int sign = axis == 1 ? -1 : 1;
            // The first one is for what is in no group.
            var ends = new double[model.countBones() + 1];
            for (int i = 0; i < faces.size(); i++) for (var it : faces.get(i)) {
                int root = model.root(model.faces().get(i).bone()) + 1;
                ends[root] = Math.max(ends[root], it.get(axis) * sign);
            }
            for (int i = 0; i < faces.size(); i++) {
                double back = ends[model.root(model.faces().get(i).bone()) + 1] - room[axis];
                if (back > 0) for (var it : faces.get(i)) {
                    double old = it.get(axis) * sign;
                    it.setComponent(axis, sign * Math.max(old - back, Math.min(old, 0)));
                }
            }
        }
    }

    /** Half as wide as the edges of the box. About equally wide on the screen, no matter how far away. */
    static double thickness(AABB box, Vec3 eye) { return Math.clamp(Math.sqrt(box.distanceToSqr(eye)) * .002, .012, .15); }

    /** A wave from the corner along its three edges, which stay bright behind it. */
    private static void drawEdges(Handle handle, AABB box, double part, double strength) {
        double thin = thickness(box, Minecraft.getInstance().gameRenderer.mainCamera().position());
        double longest = Math.max(box.getXsize(), Math.max(box.getYsize(), box.getZsize()));
        double wave = Math.max(.6, longest * .2);
        double front = (1 - (1 - part) * (1 - part)) * (longest + wave);
        // The lower edges lie on the ground.
        Vec3 at = place(handle, box).add(0, handle.y() < 0 ? thin : 0, 0);
        for (var axis : Direction.Axis.values()) {
            double length = box.max(axis) - box.min(axis);
            int way = -axis.choose(handle.x(), handle.y(), handle.z());
            drawEdge(at, axis, way, 0, Math.min(front - wave, length), thin * (1 + .5 * strength), ARGB.srgbLerp((float) strength, 0xff000000 | CornerPicker.GREEN, 0xffd8ffe6));
            drawEdge(at, axis, way, Math.max(front - wave, 0), Math.min(front, length), thin * 2.4, 0xffffffff);
        }
    }

    private static void drawEdge(Vec3 at, Direction.Axis axis, int way, double from, double to, double half, int color) {
        if (to <= from) return;
        Vec3 along = new Vec3(axis.choose(way, 0, 0), axis.choose(0, way, 0), axis.choose(0, 0, way));
        Shapes.addBar(new AABB(at.add(along.scale(from)), at.add(along.scale(to))).inflate(half), color);
    }

    /** Runs from the handle over the whole side, which stays bright behind it. Made of steps, because nothing in Minecraft is round. */
    private record Wave(Handle handle, AABB box, Vec3 eye, double age, double strength) {
        private static final double SECONDS = .45;
        private static final int ROWS = 48;

        private void draw() {
            var axis = handle.x() != 0 ? Direction.Axis.X : handle.y() != 0 ? Direction.Axis.Y : Direction.Axis.Z;
            var u = axis == Direction.Axis.X ? Direction.Axis.Y : Direction.Axis.X;
            var v = axis == Direction.Axis.Z ? Direction.Axis.Y : Direction.Axis.Z;
            double plane = place(handle, box).get(axis) + .03 * (handle.x() + handle.y() + handle.z());
            double width = (box.max(u) - box.min(u)) / 2;
            double height = (box.max(v) - box.min(v)) / 2;
            double middleU = box.min(u) + width;
            double middleV = box.min(v) + height;
            double part = Math.min(age / SECONDS, 1);
            // Fast at first, and beyond the corners at the end.
            double thick = Math.max(.35, Math.hypot(width, height) * .22);
            double radius = (1 - (1 - part) * (1 - part)) * (Math.hypot(width, height) + thick);
            double step = 1 / 8.0;
            while (height * 2 / step > ROWS) step *= 2;
            double cell = step;
            int behind = ARGB.color((int) (90 * strength), GLOW);
            int front = ARGB.color((int) ((90 + 130 * (1 - part * .5)) * strength), 0xf0fff5);
            double edge = Math.min(Math.max(1, Math.sqrt(place(handle, box).distanceTo(eye) / NEAR)) * PIXEL, Math.min(width, height) / 4);
            int border = ARGB.color((int) (210 * part * strength), 0xf0fff5);
            Gizmos.addGizmo((shapes, alpha) -> {
                var side = new Side(shapes, axis, plane, middleU, middleV);
                for (double low = -Math.ceil(height / cell) * cell; low < height; low += cell) {
                    double v0 = Math.max(low, -height);
                    double v1 = Math.min(low + cell, height);
                    if (v1 <= v0) continue;
                    double outer = Math.min(reach(radius, low + cell / 2, cell), width);
                    double inner = Math.min(reach(radius - thick, low + cell / 2, cell), width);
                    if (inner > 0) side.add(-inner, inner, v0, v1, behind);
                    if (outer > inner) {
                        side.add(-outer, -inner, v0, v1, front);
                        side.add(inner, outer, v0, v1, front);
                    }
                }
                side.add(-width, width, -height, -height + edge, border);
                side.add(-width, width, height - edge, height, border);
                side.add(-width, -width + edge, -height + edge, height - edge, border);
                side.add(width - edge, width, -height + edge, height - edge, border);
            });
        }

        /** How far a circle goes to the side in this row, in whole steps. */
        private static double reach(double radius, double row, double cell) {
            return radius <= Math.abs(row) ? 0 : Math.round(Math.sqrt(radius * radius - row * row) / cell) * cell;
        }

        private record Side(GizmoPrimitives shapes, Direction.Axis axis, double plane, double u, double v) {
            private void add(double u0, double u1, double v0, double v1, int color) {
                shapes.addQuad(at(u0, v0), at(u1, v0), at(u1, v1), at(u0, v1), color);
            }

            private Vec3 at(double a, double b) { return Shapes.point(axis, plane, u + a, v + b); }
        }
    }
}
