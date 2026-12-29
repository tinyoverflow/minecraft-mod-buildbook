package me.tinyoverflow.buildbook.mixin;

import me.tinyoverflow.buildbook.settings.Config;
import me.tinyoverflow.buildbook.site.Sites;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The planned text is there already when the player writes on a sign that is still empty. */
@Mixin(AbstractSignEditScreen.class)
abstract class SignEditScreenMixin {
    @Shadow
    @Final
    private SignText.Mutable text;
    @Shadow
    @Final
    private String[] messages;

    @Inject(method = "<init>(Lnet/minecraft/world/level/block/entity/SignBlockEntity;Lnet/minecraft/world/level/block/entity/SignTextSlot;ZLnet/minecraft/network/chat/Component;)V", at = @At("TAIL"))
    private void buildbook$fill(SignBlockEntity sign, SignTextSlot slot, boolean shouldFilter, Component title, CallbackInfo info) {
        if (!Config.SIGN_FILL.get()) return;
        for (String it : messages) if (!it.isBlank()) return;
        var planned = Sites.getText(sign.getBlockPos(), slot);
        if (planned == null) return;
        for (int i = 0; i < messages.length && i < planned.size(); i++) {
            messages[i] = planned.get(i);
            text.setLine(i, Component.literal(planned.get(i)));
        }
    }
}
