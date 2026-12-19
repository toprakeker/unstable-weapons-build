package com.toprakeker.unstableweapons.compat;

import org.bukkit.inventory.ItemStack;

/** Item data components (Paper 1.21.4+). See {@link Compat#components()}. */
public interface ComponentApi {

    /** The item saves its holder from death (death_protection component, e.g. a totem). */
    boolean deathProtection(ItemStack stack);

    /** Removes the death_protection component (a display copy that must not save anyone). */
    void removeDeathProtection(ItemStack stack);
}
