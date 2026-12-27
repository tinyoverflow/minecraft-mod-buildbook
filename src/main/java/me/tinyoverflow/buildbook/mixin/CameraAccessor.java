package me.tinyoverflow.buildbook.mixin;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Minecraft moves the view slowly from the height of one pair of eyes to another. */
@Mixin(Camera.class)
public interface CameraAccessor {
    @Accessor
    void setEyeHeight(float height);

    @Accessor
    void setEyeHeightOld(float height);
}
