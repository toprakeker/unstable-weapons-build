package com.toprakeker.unstableweapons.mixin;

import com.toprakeker.unstableweapons.common.rod.RodUseGate;
import com.toprakeker.unstableweapons.rod.UseArrival;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Stamps a "use item" packet with its arrival time while the network thread decodes it (see UseArrival). */
@Mixin(PlayerInteractItemC2SPacket.class)
public abstract class UseItemArrivalMixin implements UseArrival.Stamped {

    @Unique
    private long uw$arrival;
    @Unique
    private boolean uw$stamped;

    @Inject(method = "<init>(Lnet/minecraft/network/PacketByteBuf;)V", at = @At("TAIL"))
    private void uw$stamp(PacketByteBuf buf, CallbackInfo ci) {
        this.uw$arrival = UseArrival.nowMs();
        this.uw$stamped = true;
    }

    @Override
    public long uw$arrivalMs() {
        return uw$stamped ? uw$arrival : RodUseGate.UNKNOWN;
    }
}
