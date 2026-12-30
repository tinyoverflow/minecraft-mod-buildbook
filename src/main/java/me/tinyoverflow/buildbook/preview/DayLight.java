package me.tinyoverflow.buildbook.preview;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.joml.Vector3f;

/** How bright and colorful each level of light is, like in the overworld, but no matter where the player is and how late it is there. */
final class DayLight implements AutoCloseable {
    private static final Vector3f DAY = new Vector3f(1);
    private static final Vector3f NIGHT = new Vector3f(0x7a / 255f, 0x7a / 255f, 1);
    /** So much of the light of the sky is left. */
    private static final float NIGHT_SKY = .24f;
    private static final Vector3f TORCH = new Vector3f(0xff / 255f, 0xd8 / 255f, 0x8c / 255f);
    private static final Vector3f AMBIENT = new Vector3f(0x0a / 255f);
    /** Without the flickering. */
    private static final float BLOCKS = 1.4f;

    private Lightmap map;
    private double drawn = -1;
    private float gamma;

    /** @param night 0 is noon, 1 is midnight, and between them is the evening */
    GpuTextureView at(double night) {
        float wanted = Minecraft.getInstance().options.gamma().get().floatValue();
        if (map == null) map = new Lightmap();
        if (night == drawn && gamma == wanted) return map.getTextureView();
        drawn = night;
        gamma = wanted;
        var state = new LightmapRenderState();
        state.needsUpdate = true;
        state.blockFactor = BLOCKS;
        state.blockLightTint = TORCH;
        state.skyFactor = (float) (1 + (NIGHT_SKY - 1) * night);
        state.skyLightColor = DAY.lerp(NIGHT, (float) night, new Vector3f());
        state.ambientColor = AMBIENT;
        state.brightness = gamma;
        map.render(state);
        return map.getTextureView();
    }

    @Override
    public void close() {
        if (map != null) map.close();
    }
}
