package com.toprakeker.unstableweapons.mixin.global;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.toprakeker.unstableweapons.global.ProximityMessages;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Proximity messages: the vanilla death message only reaches players near the player who died. */
@Mixin(ServerPlayerEntity.class)
public abstract class ProximityDeathMixin {

    @WrapOperation(method = "onDeath", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/PlayerManager;broadcast(Lnet/minecraft/text/Text;Z)V"))
    private void uw$proximityDeath(PlayerManager pm, Text text, boolean overlay, Operation<Void> original) {
        if (!ProximityMessages.enabled()) original.call(pm, text, overlay);
        else ProximityMessages.broadcastNear(pm, (ServerPlayerEntity) (Object) this, text, overlay);
    }
}
