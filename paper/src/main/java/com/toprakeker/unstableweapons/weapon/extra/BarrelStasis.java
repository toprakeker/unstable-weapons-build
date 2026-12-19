package com.toprakeker.unstableweapons.weapon.extra;

import com.toprakeker.unstableweapons.compat.Compat;
import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.core.ItemData;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * Manual totem stasis (Paper twin of the Fabric class): a totem put into a POWERED barrel leaves an
 * un-interactable copy (no death protection) and goes back to the player linked to it; when the linked totem
 * pops, the copy is removed so comparators beside the barrel turn off.
 */
public final class BarrelStasis implements Listener {

    private static UnstableWeaponsPlugin mod() {
        return UnstableWeaponsPlugin.get();
    }

    private static boolean enabled() {
        return mod().config().global().getBool("totemStasis");
    }

    public static boolean isCopy(ItemStack s) {
        if (s == null || s.getType() != Material.TOTEM_OF_UNDYING || !s.hasItemMeta()) return false;
        String v = s.getItemMeta().getPersistentDataContainer().get(ItemData.key(WeaponKeys.STASIS_COPY), PersistentDataType.STRING);
        return v != null && !v.isEmpty();
    }

    public static void tick() {
        if (!enabled()) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            Inventory top = p.getOpenInventory().getTopInventory();
            if (!(top.getHolder(false) instanceof Barrel barrel)) continue;
            Block b = barrel.getBlock();
            if (!b.isBlockPowered() && !b.isBlockIndirectlyPowered()) continue;
            for (int i = 0; i < top.getSize(); i++) {
                ItemStack s = top.getItem(i);
                if (s == null || s.getType() != Material.TOTEM_OF_UNDYING || isCopy(s)) continue;
                arm(p, b, top, i, s);
            }
        }
    }

    private static void arm(Player p, Block b, Inventory top, int slot, ItemStack original) {
        String old = ItemData.read(original).getString(WeaponKeys.TOTEM_LINK);
        String link = old != null && !old.isEmpty() ? old : UUID.randomUUID().toString();
        ItemStack keep = original.clone();
        ItemData.edit(keep, pdc -> pdc.set(ItemData.key(WeaponKeys.TOTEM_LINK), PersistentDataType.STRING, link));
        ItemStack copy = original.asOne();
        if (Compat.components() != null) Compat.components().removeDeathProtection(copy);
        ItemData.edit(copy, pdc -> {
            pdc.remove(ItemData.key(WeaponKeys.TOTEM_LINK));
            pdc.set(ItemData.key(WeaponKeys.STASIS_COPY), PersistentDataType.STRING, link);
        });
        copy.editMeta(m -> {
            m.displayName(Component.text("Totem Stasis", NamedTextColor.LIGHT_PURPLE).decoration(TextDecoration.ITALIC, false));
            Compat.glint(m);
        });
        top.setItem(slot, copy);
        for (ItemStack rest : p.getInventory().addItem(keep).values()) p.getWorld().dropItem(p.getLocation(), rest);
        mod().state().section(WeaponKeys.SECTION_TOTEM_STASIS).set(link,
                b.getWorld().getKey() + ";" + b.getX() + ";" + b.getY() + ";" + b.getZ());
        mod().state().markDirty();
        p.sendActionBar(Component.text("Totem stasis armed at " + b.getX() + ", " + b.getY() + ", " + b.getZ(), NamedTextColor.LIGHT_PURPLE));
        mod().getLogger().info("totem stasis armed by " + p.getName() + " at " + b.getX() + " " + b.getY() + " " + b.getZ()
                + " (link " + link + ")");
    }

    public static void onPop(String link, LivingEntity holder) {
        if (!enabled()) return;
        var sec = mod().state().section(WeaponKeys.SECTION_TOTEM_STASIS);
        String where = sec.getString(link);
        if (where == null) return;
        sec.set(link, null);
        mod().state().markDirty();
        String[] f = where.split(";");
        if (f.length != 4) return;
        NamespacedKey k = NamespacedKey.fromString(f[0]);
        World w = k == null ? null : Bukkit.getWorld(k);
        if (w == null) return;
        Block b = w.getBlockAt(Integer.parseInt(f[1]), Integer.parseInt(f[2]), Integer.parseInt(f[3]));
        int removed = 0;
        if (b.getState() instanceof Barrel barrel) {
            Inventory inv = barrel.getInventory();
            for (int i = 0; i < inv.getSize(); i++) {
                ItemStack s = inv.getItem(i);
                if (s != null && link.equals(ItemData.read(s).getString(WeaponKeys.STASIS_COPY))) {
                    inv.setItem(i, null);
                    removed++;
                }
            }
        }
        WeaponSupport.done("totemstasis", "barrel", b.getX(), b.getY(), b.getZ(),
                removed + " copy removed after " + holder.getName() + "'s totem popped");
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent e) {
        if (isCopy(e.getCurrentItem()) || isCopy(e.getCursor())) {
            e.setCancelled(true);
            return;
        }
        if (e.getHotbarButton() >= 0 && e.getClickedInventory() != null && isCopy(e.getClickedInventory().getItem(e.getSlot()))) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent e) {
        if (isCopy(e.getOldCursor())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onHopper(InventoryMoveItemEvent e) {
        if (isCopy(e.getItem())) e.setCancelled(true);
    }
}
