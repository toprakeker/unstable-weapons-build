package com.toprakeker.unstableweapons.global;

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

    private Globals() {
    }

    public static Settings global() {
        return UnstableWeaponsPlugin.get().config().global();
    }

    public static void apply() {
        for (World w : Bukkit.getWorlds()) apply(w);
    }

    @SuppressWarnings({"deprecation", "removal"})
    public static void apply(World w) {
        boolean vanish = global().getBool(GlobalKeys.PEARL_DISAPPEAR);
        Boolean now = w.getGameRuleValue(GameRule.ENDER_PEARLS_VANISH_ON_DEATH);
        if (now == null || now != vanish) {
            w.setGameRule(GameRule.ENDER_PEARLS_VANISH_ON_DEATH, vanish);
            UnstableWeaponsPlugin.get().getLogger().info("pearl.disappear: ender_pearls_vanish_on_death = " + vanish
                    + " in " + w.getName());
        }
    }
}
