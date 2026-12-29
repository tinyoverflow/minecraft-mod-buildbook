package me.tinyoverflow.buildbook.preview;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import me.tinyoverflow.buildbook.Buildbook;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.RenderPipelines;

/** Whether Iris draws the world with a shader pack. By reflection, so it is not needed. */
final class Shaders {
    private static final MethodHandle ACTIVE = find();

    private static Class<?> owner;
    private static Field targets;
    private static Method solid;
    private static GpuTextureView from;
    private static GpuTextureView view;
    private static boolean unknown;

    private Shaders() {}

    private static MethodHandle find() {
        if (!FabricLoader.getInstance().isModLoaded("iris")) return null;
        try {
            var api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            var lookup = MethodHandles.publicLookup();
            Object instance = lookup.findStatic(api, "getInstance", MethodType.methodType(api)).invoke();
            return lookup.findVirtual(api, "isShaderPackInUse", MethodType.methodType(boolean.class)).bindTo(instance);
        } catch (Throwable e) {
            Buildbook.LOGGER.warn("This version of Iris is unknown, so schematics may look wrong with shaders", e);
            return null;
        }
    }

    /**
     * How far away everything is without glass and water. Iris keeps that for the shader packs, but not for other mods.
     *
     * @return null if this version of Iris does it in another way
     */
    static GpuTextureView getSolidDepth() {
        if (unknown) return null;
        try {
            var manager = Class.forName("net.irisshaders.iris.Iris").getMethod("getPipelineManager").invoke(null);
            var pipeline = manager.getClass().getMethod("getPipelineNullable").invoke(manager);
            if (pipeline == null) return null;
            if (pipeline.getClass() != owner) {
                targets = pipeline.getClass().getDeclaredField("renderTargets");
                targets.setAccessible(true);
                solid = targets.getType().getMethod("getDepthTextureNoTranslucents");
                owner = pipeline.getClass();
            }
            var texture = (GpuTexture) solid.invoke(targets.get(pipeline));
            if (from == null || from.texture() != texture) {
                if (from != null) from.close();
                from = RenderSystem.getDevice().createTextureView(texture);
            }
            return copy();
        } catch (ReflectiveOperationException | RuntimeException e) {
            Buildbook.LOGGER.warn("This version of Iris is unknown, so signs cannot be seen through stained glass with shaders", e);
            unknown = true;
            return null;
        }
    }

    /** Nobody but Iris can draw with its own one. */
    private static GpuTextureView copy() {
        int width = from.getWidth(0);
        int height = from.getHeight(0);
        if (view == null || view.getWidth(0) != width || view.getHeight(0) != height) {
            if (view != null) {
                view.close();
                view.texture().close();
            }
            var texture = RenderSystem.getDevice().createTexture("Buildbook depth", GpuTexture.USAGE_RENDER_ATTACHMENT, GpuFormat.D32_FLOAT, width, height, 1, 1);
            view = RenderSystem.getDevice().createTextureView(texture);
        }
        var descriptor = RenderPassDescriptor.builder(() -> "Buildbook depth").withDepthAttachment(view).build();
        try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor)) {
            RenderSystem.bindDefaultUniforms(pass);
            pass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.BLIT_DEPTH));
            pass.setUniform("InSampler", from, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            pass.draw(3, 1, 0, 0);
        }
        return view;
    }

    static boolean areActive() {
        if (ACTIVE == null) return false;
        try {
            return (boolean) ACTIVE.invoke();
        } catch (Throwable e) {
            return false;
        }
    }
}
