package com.toprakeker.unstableweapons.mixin;

import com.toprakeker.unstableweapons.weapon.extra.BarrelStasis;
import net.minecraft.block.entity.HopperBlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hoppers never pull a totem stasis copy out of its barrel. */
@Mixin(HopperBlockEntity.class)
public abstract class StasisCopyHopperMixin {

    @Inject(method = "canExtract", at = @At("HEAD"), cancellable = true, require = 0)
    private static void uw$keepStasisCopy(Inventory hopperInventory, Inventory fromInventory, ItemStack stack, int slot,
                                          Direction facing, CallbackInfoReturnable<Boolean> cir) {
        if (BarrelStasis.isCopy(stack)) cir.setReturnValue(false);
    }
}
