package com.toprakeker.unstableweapons.mixin.global;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.toprakeker.unstableweapons.global.ProximityMessages;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Proximity messages: "X left the game" only reaches players near X. */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ProximityLeaveMixin {

    @WrapOperation(method = "cleanUp", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/PlayerManager;broadcast(Lnet/minecraft/text/Text;Z)V"))
    private void uw$proximityLeave(PlayerManager pm, Text text, boolean overlay, Operation<Void> original) {
        if (!ProximityMessages.enabled()) original.call(pm, text, overlay);
        else ProximityMessages.broadcastNear(pm, ((ServerPlayNetworkHandler) (Object) this).player, text, overlay);
    }
}
