package com.toprakeker.unstableweapons.menu;

import com.toprakeker.unstableweapons.compat.Compat;
import com.toprakeker.unstableweapons.common.menu.Icon;
import com.toprakeker.unstableweapons.core.ItemData;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

/** Turns menu {@link Icon}s into item stacks (Paper twin of the Fabric MenuItems), and the Weapon Menu star. */
public final class MenuItems {

    private MenuItems() {
    }

    static NamespacedKey menuKey() {
        return ItemData.key("uw_menu");
    }

    static Component text(String s, String color) {
        NamedTextColor c = color == null ? null : NamedTextColor.NAMES.value(color);
        return Component.text(s, c == null ? NamedTextColor.WHITE : c).decoration(TextDecoration.ITALIC, false);
    }

    public static ItemStack stack(Icon icon) {
        Material m = Material.matchMaterial(icon.item());
        if (m == null || !m.isItem() || m.isAir()) m = Material.PAPER;
        ItemStack s = new ItemStack(m, icon.count());
        ItemMeta meta = s.getItemMeta();
        if (meta == null) return s;
        meta.displayName(text(icon.name(), icon.color()));
        if (!icon.lore().isEmpty()) {
            List<Component> lines = new ArrayList<>();
            for (Icon.Line l : icon.lore()) lines.add(text(l.text(), l.color()));
            meta.lore(lines);
        }
        if (icon.glint()) Compat.glint(meta);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        meta.addItemFlags(Compat.itemFlags("HIDE_ADDITIONAL_TOOLTIP", "HIDE_POTION_EFFECTS")); // renamed in 1.20.5
        if (icon.head() != null && meta instanceof SkullMeta skull) {
            try {
                Player p = Bukkit.getPlayer(UUID.fromString(icon.head()));
                if (p != null) skull.setOwningPlayer(p);
            } catch (IllegalArgumentException ignored) {
                // not a uuid: plain head
            }
        }
        s.setItemMeta(meta);
        return s;
    }

    /** The Weapon Menu star: right click opens the menu. */
    public static ItemStack menuStar() {
        ItemStack s = stack(Icon.of("minecraft:nether_star", "Weapon Menu").color("aqua")
                .lore("Right click to open the menu", "yellow").glint(true));
        ItemMeta meta = s.getItemMeta();
        meta.getPersistentDataContainer().set(menuKey(), PersistentDataType.BYTE, (byte) 1);
        s.setItemMeta(meta);
        return s;
    }

    public static boolean isMenuStar(ItemStack s) {
        if (s == null || s.getType() != Material.NETHER_STAR || !s.hasItemMeta()) return false;
        return s.getItemMeta().getPersistentDataContainer().has(menuKey(), PersistentDataType.BYTE);
    }
}
