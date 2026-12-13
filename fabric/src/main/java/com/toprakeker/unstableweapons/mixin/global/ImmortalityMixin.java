package com.toprakeker.unstableweapons.mixin.global;

import com.toprakeker.unstableweapons.global.ImmortalityService;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Smart Immortality: after the hit is applied and before vanilla checks for death / totems. */
@Mixin(PlayerEntity.class)
public abstract class ImmortalityMixin {

    @Inject(method = "applyDamage", at = @At("RETURN"))
    private void uw$smartImmortality(ServerWorld world, DamageSource source, float amount, CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayerEntity sp) ImmortalityService.afterDamage(sp, source);
    }
}
