package com.toprakeker.unstableweapons.rod;

import com.toprakeker.unstableweapons.weapon.Weapon;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;

/**
 * One right click with a weapon rod.
 *
 * @param data     copy of the rod's data compound (ItemData); write changes back with ItemData.edit(stack, ...)
 * @param itemUuid the rod's own uuid (never null for our items)
 */
public record RodUse(ServerPlayerEntity player, ServerWorld world, Hand hand, ItemStack stack, Weapon weapon,
                     NbtCompound data, String itemUuid) {

    /** The player's vanilla bobber, null when none is out. */
    public net.minecraft.entity.projectile.FishingBobberEntity hook() {
        return player.fishHook;
    }
}
