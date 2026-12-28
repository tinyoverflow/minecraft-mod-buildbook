package me.tinyoverflow.buildbook.site;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Solid things in the world with a texture and the light around them. Unlike gizmos they hide what is behind them, also water. */
final class Shapes {
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath("buildbook", "textures/site/plain.png");

    /** The place in the texture of each corner is from 0 to 1. */
    record Corners(Vec3[] points, float[] u, float[] v) {}

    /** @param white from 0 to 1, how much it glows */
    private record Face(Corners corners, Identifier texture, int color, int light, double white) {}

    private static List<Face> solid = new ArrayList<>();
    private static List<Face> ghosts = new ArrayList<>();

    private Shapes() {}

    static void clear() {
        solid = new ArrayList<>();
        ghosts = new ArrayList<>();
    }

    /** The corners have to go around the face. It is as bright as if it lies on the ground, no matter where it looks to. */
    static void add(Corners corners, Identifier texture, int color, int light, double white) {
        solid.add(new Face(corners, texture, 0xff000000 | color, light, white));
    }

    /** Shines through everything. */
    static void addGhost(Corners corners, Identifier texture, int color, double alpha) {
        // Minecraft only draws those on top if there is a gizmo among them, so this is one that nobody sees.
        if (ghosts.isEmpty()) Gizmos.point(corners.points[0], 0, 0).setAlwaysOnTop();
        ghosts.add(new Face(corners, texture, (int) (alpha * 255) << 24 | color & 0xffffff, LightCoordsUtil.FULL_BRIGHT, 0));
    }

    /** Without a texture, always bright. */
    static void addBar(AABB box, int color) {
        for (Direction side : Direction.values()) {
            var axis = side.getAxis();
            double plane = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? box.max(axis) : box.min(axis);
            var u = axis == Direction.Axis.X ? Direction.Axis.Y : Direction.Axis.X;
            var v = axis == Direction.Axis.Z ? Direction.Axis.Y : Direction.Axis.Z;
            var points = new Vec3[] {point(axis, plane, box.min(u), box.min(v)), point(axis, plane, box.min(u), box.max(v)), point(axis, plane, box.max(u), box.max(v)), point(axis, plane, box.max(u), box.min(v))};
            solid.add(new Face(new Corners(points, new float[4], new float[4]), WHITE, 0xff000000 | color, LightCoordsUtil.FULL_BRIGHT, 0));
        }
    }

    /** The other two directions are in the order x, y, z. */
    static Vec3 point(Direction.Axis axis, double plane, double u, double v) {
        return switch (axis) {
            case X -> new Vec3(plane, u, v);
            case Y -> new Vec3(u, plane, v);
            case Z -> new Vec3(u, v, plane);
        };
    }

    static void submit(LevelRenderContext context) {
        Vec3 eye = context.levelState().cameraRenderState.pos;
        var pose = context.poseStack().last().copy();
        for (var texture : texturesOf(solid)) {
            context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.entityCutout(texture, false), painter(solid, texture, eye));
        }
        // Together with the gizmos that are always on top, because everything else translucent is behind the blocks or below the water.
        if (!(context.submitNodeCollector() instanceof SubmitNodeStorage nodes)) return;
        for (var texture : texturesOf(ghosts)) {
            nodes.order(0).alwaysOnTopGizmos.submit(new CustomFeatureRenderer.Submit(pose, RenderTypes.entityTranslucent(texture, false), painter(ghosts, texture, eye)));
        }
    }

    private static List<Identifier> texturesOf(List<Face> faces) { return faces.stream().map(Face::texture).distinct().toList(); }

    private static SubmitNodeCollector.CustomGeometryRenderer painter(List<Face> faces, Identifier texture, Vec3 eye) {
        return (pose, buffer) -> {
            for (Face face : faces) if (face.texture.equals(texture)) draw(face, pose, buffer, eye);
        };
    }

    private static void draw(Face face, PoseStack.Pose pose, VertexConsumer buffer, Vec3 eye) {
        var points = face.corners.points;
        // Minecraft lights the side from which the corners go around counterclockwise, and that should be the one the player sees.
        boolean turned = points[1].subtract(points[0]).cross(points[2].subtract(points[0])).dot(eye.subtract(points[0])) < 0;
        for (int i = 0; i < 4; i++) {
            int k = turned ? 3 - i : i;
            Vec3 at = points[k].subtract(eye);
            buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z)
                .setColor(face.color)
                .setUv(face.corners.u[k], face.corners.v[k])
                .setOverlay(OverlayTexture.pack((float) face.white, false))
                .setLight(face.light)
                .setNormal(pose, 0, 1, 0);
        }
    }
}
