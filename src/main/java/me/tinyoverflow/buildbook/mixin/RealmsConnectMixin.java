package me.tinyoverflow.buildbook.mixin;

import com.mojang.realmsclient.dto.RealmsServer;
import me.tinyoverflow.buildbook.Session;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.realms.RealmsConnect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The address of a realm changes, only its id stays the same. */
@Mixin(RealmsConnect.class)
abstract class RealmsConnectMixin {
    @Inject(method = "connect", at = @At("HEAD"))
    private void buildbook$onConnect(RealmsServer server, ServerAddress address, CallbackInfo info) {
        Session.setRealm(server.id);
    }
}
