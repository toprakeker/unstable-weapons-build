package com.toprakeker.unstableweapons.weapon.extra;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.core.ItemData;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import com.toprakeker.unstableweapons.weapon.Weapon;
import java.util.logging.Level;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Totem pops (Paper): Totem of Null / Stasis Totem fire through the registry; manual totem stasis copies empty. */
public final class TotemEvents implements Listener {

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onResurrect(EntityResurrectEvent e) {
        LivingEntity holder = e.getEntity();
        ItemStack totem = totemOf(holder, e.getHand());
        if (totem == null) return;
        try {
            ItemData.Snapshot data = ItemData.read(totem);
            String id = ItemData.weaponId(totem);
            if (WeaponKeys.NULL_TOTEM.equals(id) || WeaponKeys.STASIS_TOTEM.equals(id)) {
                var weapons = UnstableWeaponsPlugin.get().weapons();
                Weapon w = weapons.get(id);
                // one tick later: Paper ignores teleports of the entity while its resurrect event is being handled
                org.bukkit.Bukkit.getScheduler().runTask(UnstableWeaponsPlugin.get(), () ->
                        weapons.fire(w, FireRequest.at(holder.getLocation().getBlock(), holder, weapons.settingsFor(w, data), data,
                                FireRequest.Source.OTHER)));
            }
            String link = data.getString(WeaponKeys.TOTEM_LINK);
            if (link != null && !link.isEmpty()) BarrelStasis.onPop(link, holder);
        } catch (RuntimeException ex) {
            UnstableWeaponsPlugin.get().getLogger().log(Level.SEVERE, "totem pop handling failed", ex);
        }
    }

    private static ItemStack totemOf(LivingEntity holder, EquipmentSlot hand) {
        EntityEquipment eq = holder.getEquipment();
        if (eq == null) return null;
        if (hand != null) {
            ItemStack s = eq.getItem(hand);
            if (s.getType() == Material.TOTEM_OF_UNDYING) return s.clone();
        }
        for (EquipmentSlot h : new EquipmentSlot[] {EquipmentSlot.HAND, EquipmentSlot.OFF_HAND}) {
            ItemStack s = eq.getItem(h);
            if (s.getType() == Material.TOTEM_OF_UNDYING) return s.clone();
        }
        return null;
    }
}
