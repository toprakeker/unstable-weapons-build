package com.toprakeker.unstableweapons.global;

import com.toprakeker.unstableweapons.compat.Compat;
import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.global.GlobalKeys;
import com.toprakeker.unstableweapons.core.ArsenalState;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Smart Immortality list on Paper: state.yml sections/global/immortal (uuid -> name). */
public final class ImmortalityService {

    private ImmortalityService() {
    }

    private static ConfigurationSection global() {
        return UnstableWeaponsPlugin.get().state().section(ArsenalState.SECTION_GLOBAL);
    }

    public static Map<String, String> read() {
        Map<String, String> out = new LinkedHashMap<>();
        ConfigurationSection s = global().getConfigurationSection(GlobalKeys.IMMORTAL);
        if (s != null) for (String k : s.getKeys(false)) out.put(k, s.getString(k, k));
        return out;
    }

    public static void write(Map<String, String> map) {
        ConfigurationSection g = global();
        g.set(GlobalKeys.IMMORTAL, null);
        ConfigurationSection s = g.createSection(GlobalKeys.IMMORTAL);
        map.forEach(s::set);
        UnstableWeaponsPlugin.get().state().markDirty();
    }

    public static boolean isImmortal(Player p) {
        ConfigurationSection s = global().getConfigurationSection(GlobalKeys.IMMORTAL);
        return s != null && s.contains(p.getUniqueId().toString());
    }

    private static boolean protector(ItemStack s) {
        if (s == null || s.getType().isAir()) return false;
        // death_protection component (1.21.4+ API); before that only totems of undying save a player
        return Compat.components() != null ? Compat.components().deathProtection(s)
                : s.getType() == org.bukkit.Material.TOTEM_OF_UNDYING;
    }

    public static boolean holdsTotem(Player p) {
        return protector(p.getInventory().getItemInMainHand()) || protector(p.getInventory().getItemInOffHand());
    }
}
