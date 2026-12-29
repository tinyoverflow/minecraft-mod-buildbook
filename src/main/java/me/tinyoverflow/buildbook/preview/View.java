package me.tinyoverflow.buildbook.preview;

import com.mojang.blaze3d.vertex.PoseStack;
import me.tinyoverflow.buildbook.mixin.GameRendererInvoker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Where points of the world are on the screen in this frame, in the pixels of the interface. */
record View(CameraRenderState camera, Matrix4f matrix, int width, int height) {
    /** @param pixels of the interface per block at that distance */
    record Point(double x, double y, double pixels) {}

    static View of(Minecraft client, int width, int height) {
        var camera = client.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
        return new View(camera, new Matrix4f(camera.projectionMatrix).mul(shaking(client, camera)).mul(camera.viewRotationMatrix), width, height);
    }

    /** The world shakes when walking or being hit. */
    private static Matrix4f shaking(Minecraft client, CameraRenderState camera) {
        // Iris has already put it into the rotation.
        if (!camera.viewRotationMatrix.equals(new Matrix4f().rotation(camera.orientation).transpose(), 1e-5f)) return new Matrix4f();
        var pose = new PoseStack();
        var renderer = (GameRendererInvoker) client.gameRenderer;
        renderer.callBobHurt(camera, pose);
        if (client.options.bobView().get()) renderer.callBobView(camera, pose);
        return new Matrix4f(pose.last().pose());
    }

    /** From where the world is really seen, relative to the camera. */
    static Vec3 eye(Minecraft client, CameraRenderState camera) {
        return new Vec3(shaking(client, camera).mul(camera.viewRotationMatrix).invert().transformPosition(new Vector3f()));
    }

    /** Null behind the camera. */
    Point find(Vec3 place) {
        var offset = place.subtract(camera.pos);
        var point = matrix.transform(new Vector4f((float) offset.x, (float) offset.y, (float) offset.z, 1));
        if (point.w < .05f) return null;
        return new Point((point.x / point.w + 1) / 2 * width, (1 - point.y / point.w) / 2 * height, Math.abs(camera.projectionMatrix.m11()) * height / 2 / point.w);
    }
}
