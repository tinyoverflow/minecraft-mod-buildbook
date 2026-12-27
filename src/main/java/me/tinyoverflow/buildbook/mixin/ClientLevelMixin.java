package me.tinyoverflow.buildbook.mixin;

import me.tinyoverflow.buildbook.site.Sites;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
    @Inject(method = "sendBlockUpdated", at = @At("HEAD"))
    private void buildbook$onChange(BlockPos pos, BlockState old, BlockState current, int flags, CallbackInfo info) {
        Sites.blockChanged(pos);
    }
}
