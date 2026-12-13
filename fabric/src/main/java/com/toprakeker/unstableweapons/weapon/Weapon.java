package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import net.minecraft.item.ItemStack;

/**
 * One weapon. To add a weapon: implement this, give it a {@link WeaponInfo} (id, settings system, item, trigger),
 * declare its settings schema in common ArsenalSchemas, and register it in {@code UnstableWeapons#registerWeapons}.
 * It is then reachable through /orbital strike, /orbital give, /orbital link and the rod handler.
 */
public interface Weapon {

    WeaponInfo info();

    default String id() {
        return info().id();
    }

    /**
     * Ticks between the trigger and {@link #fire} (a "delay" setting). {@link WeaponRegistry#fire} waits this long
     * and re-resolves a player shooter by uuid first (they may have respawned or left).
     */
    default int delayTicks(Settings settings) {
        return 0;
    }

    /** Do it now. {@code req.settings()} already has the item's overrides applied. Runs on the server thread. */
    FireResult fire(FireRequest req);

    /** Last touches on a freshly created item (durability, lore, ...). */
    default void decorate(ItemStack stack) {
    }
}
