package com.toprakeker.unstableweapons.mixin;

import com.toprakeker.unstableweapons.weapon.wither.WitherCannonAccess;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.projectile.ExplosiveProjectileEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Cannon skulls keep their lane: the blasts of the skulls that already landed must not push the
 * ones still flying, and hitting a skull must not bat it away. Vanilla 1.21+ skulls keep accelerating
 * along whatever direction they are pushed to, so one nudge sent them off across the map.
 */
@Mixin(ExplosiveProjectileEntity.class)
public abstract class CannonSkullStabilityMixin {

    @Inject(method = "damage", at = @At("HEAD"), cancellable = true)
    private void toa$noDeflect(ServerWorld world, DamageSource source, float amount,
                                         CallbackInfoReturnable<Boolean> cir) {
        if (WitherCannonAccess.isCannonSkull((Entity) (Object) this)) cir.setReturnValue(false);
    }
}
