package com.toprakeker.unstableweapons.rod;

import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.rod.RodUseGate;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.core.ArsenalState;
import com.toprakeker.unstableweapons.core.ItemData;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import com.toprakeker.unstableweapons.weapon.Weapon;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;

/**
 * Entry point of every right click with one of our items (Fabric UseItemCallback, registered in UnstableWeapons).
 * Fishing rods go to the active {@link RodMode} (THE hook for vanilla / unstable rods); USE-trigger items
 * (railgun crossbow) fire here. Bobber-side events the unstable mode needs (bobber hits an entity, bobber
 * removed, ...) are not routed yet: add a mixin on FishingBobberEntity that calls into the mode.
 */
public final class RodHandler {

    private final RodUseGate gate = new RodUseGate();

    public ActionResult onUse(ServerPlayerEntity player, ServerWorld world, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        String weaponId = ItemData.weaponId(stack);
        if (weaponId == null) return ActionResult.PASS;
        Weapon weapon = UnstableWeapons.get().weapons().get(weaponId);
        if (weapon == null) return ActionResult.PASS; // item from a newer version
        if (!com.toprakeker.unstableweapons.global.OwnerBinding.allowUse(player, stack)) return ActionResult.FAIL; // orbitalOwnership
        NbtCompound data = ItemData.read(stack);
        String uuid = ItemData.uuid(data);
        if (uuid == null) return ActionResult.PASS;
        WeaponInfo info = weapon.info();
        if (info.item() == WeaponInfo.ItemBase.FISHING_ROD && stack.isOf(Items.FISHING_ROD)) {
            // one click = one rod action: the repeats of a held use button (every 4 ticks) are swallowed, told
            // apart by when the use packet arrived (UseArrival; unknown for fake players)
            var server = world.getServer();
            if (!gate.accept(uuid, server.getTicks(), UseArrival.nowMs(), UseArrival.take(),
                    1000.0 / Math.max(0.1, server.getTickManager().getTickRate()))) {
                return ActionResult.FAIL;
            }
            return UnstableWeapons.get().rodModes().current().onUse(new RodUse(player, world, hand, stack, weapon, data, uuid));
        }
        if (info.trigger() == WeaponInfo.Trigger.USE) return useItem(player, world, hand, stack, weapon, data, uuid);
        return ActionResult.PASS;
    }

    /** Railgun (TOS): the item is consumed at once and the weapon fires after its delay setting. */
    private static ActionResult useItem(ServerPlayerEntity player, ServerWorld world, Hand hand, ItemStack stack,
                                        Weapon weapon, NbtCompound data, String uuid) {
        ArsenalState state = ArsenalState.get(world.getServer());
        if (state.isBurned(uuid)) {
            VanillaRodMode.destroy(player, hand, stack);
            return ActionResult.SUCCESS;
        }
        state.burn(uuid);
        VanillaRodMode.destroy(player, hand, stack);
        var weapons = UnstableWeapons.get().weapons();
        weapons.fire(weapon, new FireRequest(world, player.getBlockPos(), player.getEyePos(), player,
                weapons.settingsFor(weapon, data), data, FireRequest.Source.ITEM));
        return ActionResult.SUCCESS;
    }
}
