package com.toprakeker.unstableweapons.mixin;

import com.toprakeker.unstableweapons.weapon.wither.WitherCannonAccess;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ProjectileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Cannon skulls start stacked on one point; stop them from hitting each other. */
@Mixin(ProjectileEntity.class)
public abstract class ProjectileEntityMixin {

    @Inject(method = "canHit(Lnet/minecraft/entity/Entity;)Z", at = @At("HEAD"), cancellable = true)
    private void toa$ignoreSiblings(Entity target, CallbackInfoReturnable<Boolean> cir) {
        if (WitherCannonAccess.isCannonSkull((Entity) (Object) this) && WitherCannonAccess.isCannonSkull(target)) {
            cir.setReturnValue(false);
        }
    }
}
