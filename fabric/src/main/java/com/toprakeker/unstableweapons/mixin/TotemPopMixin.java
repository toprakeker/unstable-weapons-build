package com.toprakeker.unstableweapons.mixin;

import com.toprakeker.unstableweapons.common.TotemLockout;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Every totem pop (vanilla returns true when a totem saved the entity) starts a strict 10 tick window: last damage
 * to the maximum and the hurt cooldown held, so vanilla rejects every hit until the window ends (see TotemLockout).
 */
@Mixin(LivingEntity.class)
public abstract class TotemPopMixin {

    @Shadow
    protected float lastDamageTaken;

    @Inject(method = "tryUseDeathProtector", at = @At("RETURN"))
    private void toa$totemPopped(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ()) return;
        LivingEntity self = (LivingEntity) (Object) this;
        TotemLockout.popped(self.getUuid());
        lastDamageTaken = TotemLockout.LAST_DAMAGE;
        self.timeUntilRegen = TotemLockout.holdTicks(self.timeUntilRegen, 20);
        com.toprakeker.unstableweapons.common.airdefense.AirDefenseField.onTotemPop(self.getUuid().toString(), self.getName().getString()); // Air Defense pop count
    }
}
