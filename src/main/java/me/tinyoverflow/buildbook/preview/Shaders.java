package me.tinyoverflow.buildbook.preview;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import me.tinyoverflow.buildbook.Buildbook;
import net.fabricmc.loader.api.FabricLoader;

/** Whether Iris draws the world with a shader pack. By reflection, so it is not needed. */
final class Shaders {
    private static final MethodHandle ACTIVE = find();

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

    static boolean areActive() {
        if (ACTIVE == null) return false;
        try {
            return (boolean) ACTIVE.invoke();
        } catch (Throwable e) {
            return false;
        }
    }
}
