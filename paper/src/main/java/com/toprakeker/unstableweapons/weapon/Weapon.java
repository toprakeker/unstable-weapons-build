package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import org.bukkit.inventory.ItemStack;

/**
 * One weapon (Paper twin of the Fabric interface). To add one: implement, declare its settings schema in common
 * ArsenalSchemas, register it in {@code UnstableWeaponsPlugin#registerWeapons}.
 */
public interface Weapon {

    WeaponInfo info();

    default String id() {
        return info().id();
    }

    /** Ticks between trigger and {@link #fire}; WeaponRegistry waits and re-resolves a player shooter. */
    default int delayTicks(Settings settings) {
        return 0;
    }

    FireResult fire(FireRequest req);

    default void decorate(ItemStack stack) {
    }
}
