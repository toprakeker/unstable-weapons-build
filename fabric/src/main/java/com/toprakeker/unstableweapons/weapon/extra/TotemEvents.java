package com.toprakeker.unstableweapons.weapon.extra;

import com.toprakeker.unstableweapons.compat.Stacks;
import com.toprakeker.unstableweapons.compat.Nbt;
import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.core.ItemData;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import com.toprakeker.unstableweapons.weapon.Weapon;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;

/**
 * Totem pops (TotemOfNullMixin): Totem of Null / Stasis Totem fire through the weapon registry (their delay
 * settings apply), a totem kept by manual totem stasis empties its barrel copy.
 */
public final class TotemEvents {

    private TotemEvents() {
    }

    /** The stack vanilla will use for the pop (main hand first), copied before it is consumed; null if none. */
    public static ItemStack findTotem(LivingEntity e) {
        for (Hand h : Hand.values()) {
            ItemStack s = e.getStackInHand(h);
            if (Stacks.savesFromDeath(s)) return s.copy();
        }
        return null;
    }

    public static void onPop(LivingEntity holder, ItemStack totem) {
        if (!(holder.getEntityWorld() instanceof ServerWorld world)) return;
        try {
            NbtCompound data = ItemData.read(totem);
            String id = ItemData.weaponId(totem);
            if (WeaponKeys.NULL_TOTEM.equals(id) || WeaponKeys.STASIS_TOTEM.equals(id)) {
                var weapons = UnstableWeapons.get().weapons();
                Weapon w = weapons.get(id);
                weapons.fire(w, new FireRequest(world, holder.getBlockPos(), holder.getEntityPos(), holder,
                        weapons.settingsFor(w, data), data, FireRequest.Source.OTHER));
            }
            String link = Nbt.string(data, WeaponKeys.TOTEM_LINK).orElse("");
            if (!link.isEmpty()) BarrelStasis.onPop(world.getServer(), link, holder);
        } catch (RuntimeException ex) {
            UnstableWeapons.LOG.error("totem pop handling failed", ex);
        }
    }
}
