package com.toprakeker.unstableweapons.global;

import com.toprakeker.unstableweapons.compat.Compat;
import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.global.GlobalKeys;
import com.toprakeker.unstableweapons.common.settings.Settings;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.World;

/**
 * Global (/oconfig) systems on Paper (twin of the Fabric package): GlobalsListener has the event side,
 * {@link #apply} pushes settings that are game state (pearl.disappear -> ender pearl game rule) on enable, on world
 * load and after every /oconfig change.
 */
public final class Globals {

    static {
        // recipe settings (/oconfig recipe nuke|stab) only accept items that exist
        com.toprakeker.unstableweapons.common.config.ArsenalSchemas.itemExists = id -> {
            org.bukkit.Material m = org.bukkit.Material.matchMaterial(id);
            return m != null && m.isItem();
        };
    }

    private Globals() {
    }

    public static Settings global() {
        return UnstableWeaponsPlugin.get().config().global();
    }

    /** pearl.disappear on: the dead player's thrown pearls vanish right away, in every world. */
    public static int discardPearls(java.util.UUID owner) {
        int n = 0;
        for (World w : Bukkit.getWorlds()) {
            for (org.bukkit.entity.EnderPearl p : w.getEntitiesByClass(org.bukkit.entity.EnderPearl.class)) {
                if (p.getShooter() instanceof org.bukkit.entity.Player s && s.getUniqueId().equals(owner)) {
                    p.remove();
                    n++;
                }
            }
        }
        return n;
    }

    public static void apply() {
        for (World w : Bukkit.getWorlds()) apply(w);
    }

    @SuppressWarnings({"deprecation", "removal"})
    public static void apply(World w) {
        boolean vanish = global().getBool(GlobalKeys.PEARL_DISAPPEAR);
        GameRule<Boolean> rule = Compat.pearlsVanishRule();
        if (rule == null) return; // 1.20.1: no such game rule, pearls always vanish
        Boolean now = w.getGameRuleValue(rule);
        if (now == null || now != vanish) {
            w.setGameRule(rule, vanish);
            UnstableWeaponsPlugin.get().getLogger().info("pearl.disappear: ender_pearls_vanish_on_death = " + vanish
                    + " in " + w.getName());
        }
    }
}
