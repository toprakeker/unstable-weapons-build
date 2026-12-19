package com.toprakeker.unstableweapons.modern;

import com.toprakeker.unstableweapons.compat.ComponentApi;
import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.inventory.ItemStack;

/** Loaded by Compat only when the data component API exists (Paper 1.21.4+). */
@SuppressWarnings("UnstableApiUsage")
public final class ComponentApiImpl implements ComponentApi {

    @Override
    public boolean deathProtection(ItemStack stack) {
        return stack.hasData(DataComponentTypes.DEATH_PROTECTION);
    }

    @Override
    public void removeDeathProtection(ItemStack stack) {
        stack.unsetData(DataComponentTypes.DEATH_PROTECTION);
    }
}
