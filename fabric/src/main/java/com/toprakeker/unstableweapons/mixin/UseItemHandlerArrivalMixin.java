package com.toprakeker.unstableweapons.mixin;

import com.toprakeker.unstableweapons.common.rod.RodUseGate;
import com.toprakeker.unstableweapons.rod.UseArrival;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hands the arrival stamp of the "use item" packet to RodHandler for the duration of the use (see UseArrival). */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class UseItemHandlerArrivalMixin {

    @Inject(method = "onPlayerInteractItem", at = @At("HEAD"))
    private void uw$arrivalIn(PlayerInteractItemC2SPacket packet, CallbackInfo ci) {
        UseArrival.set(((UseArrival.Stamped) packet).uw$arrivalMs());
    }

    @Inject(method = "onPlayerInteractItem", at = @At("RETURN"))
    private void uw$arrivalOut(PlayerInteractItemC2SPacket packet, CallbackInfo ci) {
        UseArrival.set(RodUseGate.UNKNOWN);
    }
}
