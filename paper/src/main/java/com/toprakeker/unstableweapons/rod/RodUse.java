package com.toprakeker.unstableweapons.rod;

import com.toprakeker.unstableweapons.core.ItemData;
import com.toprakeker.unstableweapons.weapon.Weapon;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** One fish event with a weapon rod. {@code data} is a snapshot; write with ItemData.edit(stack, ...). */
public record RodUse(Player player, EquipmentSlot hand, ItemStack stack, Weapon weapon, ItemData.Snapshot data,
                     String itemUuid) {
}
