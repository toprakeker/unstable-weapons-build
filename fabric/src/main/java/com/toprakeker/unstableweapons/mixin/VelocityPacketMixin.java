package com.toprakeker.unstableweapons.mixin;

import com.toprakeker.unstableweapons.weapon.wither.WitherCannonAccess;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Clients don't know a cannon skull's push, so they predicted its flight wrong and every correction made the
 * bowl look scattered. Clients get zero velocity for cannon skulls (no guessing); the strike sends their exact
 * position every tick instead. Server physics are untouched.
 */
@Mixin(EntityVelocityUpdateS2CPacket.class)
public abstract class VelocityPacketMixin {

    @Shadow @Final @Mutable private Vec3d velocity;
    @Shadow @Final private int entityId;

    @Inject(method = "<init>(ILnet/minecraft/util/math/Vec3d;)V", at = @At("TAIL"))
    private void toa$byId(int id, Vec3d v, CallbackInfo ci) {
        if (WitherCannonAccess.CLIENT_STILL.contains(id)) this.velocity = Vec3d.ZERO;
    }

    @Inject(method = "<init>(Lnet/minecraft/entity/Entity;)V", at = @At("TAIL"))
    private void toa$byEntity(Entity e, CallbackInfo ci) {
        if (WitherCannonAccess.CLIENT_STILL.contains(e.getId())) this.velocity = Vec3d.ZERO;
    }
}
