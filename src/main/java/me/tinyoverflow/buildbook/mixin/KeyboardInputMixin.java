package me.tinyoverflow.buildbook.mixin;

import me.tinyoverflow.buildbook.site.CornerPicker;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The keys move the camera then, and the server should not think that they move the player. */
@Mixin(KeyboardInput.class)
abstract class KeyboardInputMixin extends ClientInput {
    @Inject(method = "tick", at = @At("TAIL"))
    private void buildbook$stand(CallbackInfo info) {
        if (!CornerPicker.isFlying()) return;
        keyPresses = Input.EMPTY;
        moveVector = Vec2.ZERO;
    }
}
