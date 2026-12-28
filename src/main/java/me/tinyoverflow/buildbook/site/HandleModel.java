package me.tinyoverflow.buildbook.site;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.ArrayList;
import java.util.List;
import me.tinyoverflow.buildbook.Buildbook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * What a handle looks like and how it moves. Resource packs can replace the files.
 * @param show when the player looks at it, and it stays like at the end
 * @param hide when they look away
 */
record HandleModel(AnimatedModel model, List<Identifier> textures, AnimatedModel.Clip show, AnimatedModel.Clip hide) {
    /** From the topmost resource pack whose file can be used. */
    static HandleModel load(String name) {
        var client = Minecraft.getInstance();
        var file = Identifier.fromNamespaceAndPath("buildbook", "blockbench/" + name + ".bbmodel");
        for (var resource : client.getResourceManager().getResourceStack(file).reversed()) {
            try (var reader = resource.openAsReader()) {
                var model = new AnimatedModel(JsonParser.parseReader(reader).getAsJsonObject());
                var show = model.clip("show");
                var hide = model.clip("hide");
                var textures = new ArrayList<Identifier>();
                for (byte[] png : model.textures()) {
                    var id = Identifier.fromNamespaceAndPath("buildbook", "site/" + name + "/" + textures.size());
                    var image = NativeImage.read(png);
                    client.getTextureManager().register(id, new DynamicTexture(id::toString, image));
                    textures.add(id);
                }
                return new HandleModel(model, textures, show, hide);
            } catch (Exception e) {
                Buildbook.LOGGER.error("{} of the resource pack {} cannot be used", file, resource.sourcePackId(), e);
            }
        }
        throw new IllegalStateException(file + " is missing");
    }

    /** Goes from one animation to the other, also if the first one has not ended. */
    static final class Player {
        /** Seconds until nothing of the last movement is left. */
        private static final double BLEND = .05;
        private final HandleModel handle;
        private AnimatedModel.Clip clip;
        private AnimatedModel.Pose from;
        private AnimatedModel.Pose pose;
        private double time;

        Player(HandleModel handle) {
            this.handle = handle;
            clip = handle.hide;
            time = clip.length();
            from = pose = handle.model.pose(clip, time);
        }

        AnimatedModel.Pose play(boolean shown, double seconds) {
            var wanted = shown ? handle.show : handle.hide;
            if (clip != wanted) {
                clip = wanted;
                from = pose;
                time = 0;
            }
            time += seconds;
            pose = from.mix(handle.model.pose(clip, time), Math.min(time / BLEND, 1));
            return pose;
        }
    }
}
