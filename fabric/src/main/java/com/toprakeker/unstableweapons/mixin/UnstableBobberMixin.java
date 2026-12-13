package com.toprakeker.unstableweapons.mixin;

import com.toprakeker.unstableweapons.rod.UnstableRodMode;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Unstable rods: a bobber of an armed rod stays out while its owner is alive and within vanilla's 32 blocks, even
 * when the owner holds no fishing rod (vanilla drops it as soon as no rod is in hand, e.g. right after another rod
 * broke). Plain bobbers keep the vanilla rule.
 */
@Mixin(FishingBobberEntity.class)
abstract class UnstableBobberMixin {

    @Inject(method = "removeIfInvalid", at = @At("HEAD"), cancellable = true)
    private void uw$keepArmedBobber(PlayerEntity player, CallbackInfoReturnable<Boolean> cir) {
        FishingBobberEntity self = (FishingBobberEntity) (Object) this;
        if (!self.getCommandTags().contains(UnstableRodMode.BOBBER_TAG)) return;
        if (!player.isRemoved() && player.isAlive() && self.squaredDistanceTo(player) <= 1024.0) cir.setReturnValue(false);
    }
}
