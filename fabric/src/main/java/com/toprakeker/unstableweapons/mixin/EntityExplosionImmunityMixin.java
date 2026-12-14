package com.toprakeker.unstableweapons.mixin;

import com.toprakeker.unstableweapons.common.pattern.StrikeIsolation;
import com.toprakeker.unstableweapons.weapon.PatternRuntime;
import com.toprakeker.unstableweapons.weapon.StrikeMember;
import com.toprakeker.unstableweapons.weapon.wither.WitherCannonAccess;
import net.minecraft.entity.Entity;
import net.minecraft.world.explosion.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Explosions don't push (or hurt) cannon skulls in flight; and the TNT of a nuke strike is not pushed by the
 * explosions of another nuke strike (OSC "nuke isolateStrikes": only tagged TNT, see {@link StrikeIsolation}).
 */
@Mixin(Entity.class)
public abstract class EntityExplosionImmunityMixin {

    @Inject(method = "isImmuneToExplosion", at = @At("HEAD"), cancellable = true)
    private void toa$immune(Explosion explosion, CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
        if (self instanceof StrikeMember tnt) {
            int mine = tnt.uw$strikeId();
            if (mine != 0 && explosion.getEntity() instanceof StrikeMember source
                    && StrikeIsolation.shields(mine, source.uw$strikeId())) {
                PatternRuntime.shielded(mine);
                cir.setReturnValue(true);
            }
            return;
        }
        if (WitherCannonAccess.isCannonSkull(self)) cir.setReturnValue(true);
    }
}
