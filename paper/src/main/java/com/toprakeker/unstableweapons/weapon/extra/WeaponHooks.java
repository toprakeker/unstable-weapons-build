package com.toprakeker.unstableweapons.weapon.extra;

import com.toprakeker.unstableweapons.weapon.BossWeapon;
import com.toprakeker.unstableweapons.weapon.MafiaWeapon;
import com.toprakeker.unstableweapons.weapon.MagazineWeapon;
import com.toprakeker.unstableweapons.weapon.NullTotemWeapon;
import com.toprakeker.unstableweapons.weapon.StasisTotemWeapon;
import com.toprakeker.unstableweapons.weapon.ThornsWeapon;
import com.toprakeker.unstableweapons.weapon.WeaponRegistry;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

/** Wiring of the weapons agent's weapons on Paper (called from UnstableWeaponsPlugin, two lines). */
public final class WeaponHooks {

    private WeaponHooks() {
    }

    public static void registerWeapons(WeaponRegistry weapons) {
        weapons.register(new BossWeapon());
        weapons.register(new MafiaWeapon());
        weapons.register(new ThornsWeapon());
        weapons.register(new NullTotemWeapon());
        weapons.register(new StasisTotemWeapon());
        weapons.register(new MagazineWeapon());
        weapons.register(new com.toprakeker.unstableweapons.weapon.resonator.ResonatorWeapon());
        weapons.register(new com.toprakeker.unstableweapons.weapon.airdefense.AirDefenseWeapon());
    }

    public static void init(JavaPlugin plugin) {
        com.toprakeker.unstableweapons.weapon.resonator.Resonators.init(plugin); // Sonic Resonator strikes
        com.toprakeker.unstableweapons.weapon.airdefense.AirDefenses.init(plugin); // Air Defense fountains
        Bukkit.getPluginManager().registerEvents(new HookMemory(), plugin);
        Bukkit.getPluginManager().registerEvents(new TotemEvents(), plugin);
        Bukkit.getPluginManager().registerEvents(new BarrelStasis(), plugin);
        Bukkit.getPluginManager().registerEvents(new org.bukkit.event.Listener() {
            @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
            public void onDeath(org.bukkit.event.entity.EntityDeathEvent e) {
                ThornsMachines.onDeath(e.getEntity().getUniqueId());
            }
        }, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            ThornsMachines.tick();
            Magazines.tick();
            BarrelStasis.tick();
            StrikeLog.tick();
        }, 1L, 1L);
    }

    public static void shutdown() {
        com.toprakeker.unstableweapons.weapon.resonator.Resonators.stopAll();
        com.toprakeker.unstableweapons.weapon.airdefense.AirDefenses.stopAll();
        ThornsMachines.stopAll();
        Magazines.kill(null);
    }
}
