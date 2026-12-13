package com.toprakeker.unstableweapons.mixin;

import com.toprakeker.unstableweapons.weapon.extra.BarrelStasis;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.collection.DefaultedList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Totem stasis copies cannot be clicked, swapped or thrown out of their barrel. */
@Mixin(ScreenHandler.class)
public abstract class StasisCopySlotMixin {

    @Shadow
    @Final
    public DefaultedList<Slot> slots;

    @Inject(method = "onSlotClick", at = @At("HEAD"), cancellable = true)
    private void uw$lockStasisCopy(int slotIndex, int button, SlotActionType actionType, PlayerEntity player, CallbackInfo ci) {
        if (slotIndex >= 0 && slotIndex < slots.size() && BarrelStasis.isCopy(slots.get(slotIndex).getStack())) ci.cancel();
    }
}
