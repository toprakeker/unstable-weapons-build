package com.toprakeker.unstableweapons.mixin;

import com.toprakeker.unstableweapons.weapon.wither.WitherCannonAccess;
import net.minecraft.entity.Entity;
import net.minecraft.world.explosion.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Explosions don't push (or hurt) cannon skulls in flight. */
@Mixin(Entity.class)
public abstract class EntityExplosionImmunityMixin {

    @Inject(method = "isImmuneToExplosion", at = @At("HEAD"), cancellable = true)
    private void toa$immune(Explosion explosion, CallbackInfoReturnable<Boolean> cir) {
        if (WitherCannonAccess.isCannonSkull((Entity) (Object) this)) cir.setReturnValue(true);
    }
}
