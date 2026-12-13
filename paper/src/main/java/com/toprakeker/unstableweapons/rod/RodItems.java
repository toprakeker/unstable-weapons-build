package com.toprakeker.unstableweapons.rod;

import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.rod.ArmedRod;
import com.toprakeker.unstableweapons.common.rod.RodUses;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.core.ItemData;
import com.toprakeker.unstableweapons.weapon.Weapon;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/** Rod item helpers (Paper twin): uses / infinite (PDC + damage bar), personal names, find a rod by uuid. */
public final class RodItems {

    private RodItems() {
    }

    public static int uses(ItemData.Snapshot data) {
        return data.getInt(ArsenalIds.ITEM_USES, RodUses.DEFAULT);
    }

    public static boolean infinite(ItemData.Snapshot data) {
        return data.getInt(ArsenalIds.ITEM_INFINITE, 0) != 0;
    }

    public static ItemStack create(Weapon w, int uses, boolean infinite, String name, Consumer<PersistentDataContainer> fill) {
        ItemStack stack = ItemData.create(w, pdc -> {
            pdc.set(ItemData.key(ArsenalIds.ITEM_USES), PersistentDataType.INTEGER, RodUses.clamp(uses));
            if (infinite) pdc.set(ItemData.key(ArsenalIds.ITEM_INFINITE), PersistentDataType.INTEGER, 1);
            fill.accept(pdc);
        });
        applyUses(stack, RodUses.clamp(uses), infinite);
        if (name != null && !name.isBlank()) {
            stack.editMeta(m -> m.displayName(Component.text(name).decoration(TextDecoration.ITALIC, true).color(NamedTextColor.WHITE)));
        }
        return stack;
    }

    public static void applyUses(ItemStack stack, int left, boolean infinite) {
        stack.editMeta(meta -> {
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            pdc.set(ItemData.key(ArsenalIds.ITEM_USES), PersistentDataType.INTEGER, left);
            if (infinite) pdc.set(ItemData.key(ArsenalIds.ITEM_INFINITE), PersistentDataType.INTEGER, 1);
            else pdc.remove(ItemData.key(ArsenalIds.ITEM_INFINITE));
            if (stack.getType() == Material.FISHING_ROD && meta instanceof Damageable d) {
                d.setDamage(RodUses.damage(left, infinite, Material.FISHING_ROD.getMaxDurability()));
            }
            meta.setUnbreakable(infinite);
        });
    }

    public static void putBobber(ItemStack stack, ArmedRod r) {
        ItemData.edit(stack, pdc -> {
            pdc.set(ItemData.key(ArsenalIds.ITEM_BOBBER_DIM), PersistentDataType.STRING, r.dim());
            pdc.set(ItemData.key(ArsenalIds.ITEM_BOBBER_X), PersistentDataType.DOUBLE, r.x());
            pdc.set(ItemData.key(ArsenalIds.ITEM_BOBBER_Y), PersistentDataType.DOUBLE, r.y());
            pdc.set(ItemData.key(ArsenalIds.ITEM_BOBBER_Z), PersistentDataType.DOUBLE, r.z());
        });
    }

    public static void clearBobber(ItemStack stack) {
        ItemData.edit(stack, pdc -> {
            for (String k : new String[] {ArsenalIds.ITEM_BOBBER_DIM, ArsenalIds.ITEM_BOBBER_X, ArsenalIds.ITEM_BOBBER_Y,
                    ArsenalIds.ITEM_BOBBER_Z}) {
                pdc.remove(ItemData.key(k));
            }
        });
    }

    /** The stack with this item uuid in the player's inventory (incl. offhand), or null. */
    public static ItemStack find(Player p, String uuid) {
        if (p == null || uuid == null) return null;
        for (ItemStack s : p.getInventory().getContents()) {
            if (s != null && !s.getType().isAir() && uuid.equals(ItemData.read(s).getString(ArsenalIds.ITEM_UUID))) return s;
        }
        return null;
    }

    public static Material baseItem(WeaponInfo info) {
        return switch (info.item()) {
            case CROSSBOW -> Material.CROSSBOW;
            case TOTEM -> Material.TOTEM_OF_UNDYING;
            default -> Material.FISHING_ROD;
        };
    }
}
