package com.toprakeker.unstableweapons.mixin;

import com.toprakeker.unstableweapons.weapon.extra.TotemEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Which totem popped: copied at HEAD (before vanilla consumes it), handled at RETURN when the pop happened. */
@Mixin(LivingEntity.class)
public abstract class TotemOfNullMixin {

    @Unique
    private ItemStack uw$popTotem;

    @Inject(method = "tryUseDeathProtector", at = @At("HEAD"))
    private void uw$captureTotem(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        uw$popTotem = TotemEvents.findTotem((LivingEntity) (Object) this);
    }

    @Inject(method = "tryUseDeathProtector", at = @At("RETURN"))
    private void uw$totemPopped(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        ItemStack totem = uw$popTotem;
        uw$popTotem = null;
        if (cir.getReturnValueZ() && totem != null) TotemEvents.onPop((LivingEntity) (Object) this, totem);
    }
}
