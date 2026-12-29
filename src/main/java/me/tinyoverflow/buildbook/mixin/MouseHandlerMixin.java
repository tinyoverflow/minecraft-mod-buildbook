package me.tinyoverflow.buildbook.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import java.nio.file.Path;
import java.util.List;
import me.tinyoverflow.buildbook.Drops;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    /** The first list has the names, the second one the files. */
    @Inject(method = "onDrop", at = @At("TAIL"))
    private void buildbook$drop(long handle, List<String> rawPaths, CallbackInfo info, @Local(ordinal = 1) List<Path> files) { Drops.drop(files); }
}
