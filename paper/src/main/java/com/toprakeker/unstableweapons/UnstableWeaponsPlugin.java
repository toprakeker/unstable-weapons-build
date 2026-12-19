package com.toprakeker.unstableweapons;

import com.toprakeker.unstableweapons.command.OConfigCommand;
import com.toprakeker.unstableweapons.command.OrbitalCommand;
import com.toprakeker.unstableweapons.common.TotemLockout;
import com.toprakeker.unstableweapons.common.config.ArsenalConfig;
import com.toprakeker.unstableweapons.core.ArsenalState;
import com.toprakeker.unstableweapons.core.ConfigFile;
import com.toprakeker.unstableweapons.core.ItemData;
import com.toprakeker.unstableweapons.core.Permissions;
import com.toprakeker.unstableweapons.death.DeathHandler;
import com.toprakeker.unstableweapons.rod.RodHandler;
import com.toprakeker.unstableweapons.rod.RodMode;
import com.toprakeker.unstableweapons.rod.Profiles;
import com.toprakeker.unstableweapons.rod.RodModes;
import com.toprakeker.unstableweapons.rod.UnstableRodMode;
import com.toprakeker.unstableweapons.rod.VanillaRodMode;
import com.toprakeker.unstableweapons.weapon.CombatListener;
import com.toprakeker.unstableweapons.weapon.NukeWeapon;
import com.toprakeker.unstableweapons.weapon.RailgunWeapon;
import com.toprakeker.unstableweapons.weapon.StabWeapon;
import com.toprakeker.unstableweapons.weapon.StasisWeapon;
import com.toprakeker.unstableweapons.weapon.WeaponRegistry;
import com.toprakeker.unstableweapons.weapon.WitherCannonWeapon;
import com.toprakeker.unstableweapons.weapon.WolfWeapon;
import com.toprakeker.unstableweapons.weapon.wither.WitherCannonAccess;
import com.toprakeker.unstableweapons.command.BukkitCommands;
import com.toprakeker.unstableweapons.command.CommandPlatform;
import com.toprakeker.unstableweapons.compat.Compat;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Unstable Weapons (Paper). Wiring only; see ARCHITECTURE.md. Rod modes and weapons are registered before the
 * config is loaded (their ids are valid setting values).
 */
public final class UnstableWeaponsPlugin extends JavaPlugin {

    private static UnstableWeaponsPlugin instance;

    private final WeaponRegistry weapons = new WeaponRegistry();
    private final Permissions permissions = new Permissions();
    private final Profiles profiles = new Profiles();
    private ConfigFile configFile;
    private ArsenalState state;
    private RodModes rodModes;

    public static UnstableWeaponsPlugin get() {
        return instance;
    }

    public ArsenalConfig config() {
        return configFile.config();
    }

    public ConfigFile configFile() {
        return configFile;
    }

    public ArsenalState state() {
        return state;
    }

    public WeaponRegistry weapons() {
        return weapons;
    }

    public RodModes rodModes() {
        return rodModes;
    }

    public Permissions permissions() {
        return permissions;
    }

    /** Personal settings / presets per player (rods agent). */
    public Profiles profiles() {
        return profiles;
    }

    @Override
    public void onEnable() {
        instance = this;
        ItemData.init(this);
        configFile = new ConfigFile(this);
        rodModes = new RodModes(() -> config().global().getString("rod"));
        registerRodModes();
        registerWeapons();
        configFile.load();
        state = new ArsenalState(this);

        WitherCannonWeapon wither = (WitherCannonWeapon) weapons.get("wither");
        Bukkit.getPluginManager().registerEvents(new RodHandler(), this);
        Bukkit.getPluginManager().registerEvents(new CombatListener(), this);
        Bukkit.getPluginManager().registerEvents(new DeathHandler(), this);
        com.toprakeker.unstableweapons.weapon.extra.WeaponHooks.init(this); // hook memory, totems, barrel stasis, ticks
        Bukkit.getPluginManager().registerEvents(new com.toprakeker.unstableweapons.global.GlobalsListener(), this);
        com.toprakeker.unstableweapons.menu.Menus.init(this); // chest GUI: menu sessions, Weapon Menu star
        com.toprakeker.unstableweapons.global.Globals.apply();
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            TotemLockout.tick();
            wither.tick();
            for (RodMode m : rodModes.all()) m.tick();
        }, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(this, state::flush, 20L, 20L);
        CommandPlatform commands = Compat.brigadierCommands()
                ? Compat.modern("PaperCommands", CommandPlatform.class) : new BukkitCommands();
        commands.register(this, List.of(
                new CommandPlatform.Tree(OrbitalCommand.build().build(), "Unstable Weapons orbital weapons"),
                new CommandPlatform.Tree(OConfigCommand.build().build(), "Unstable Weapons global config")));
        com.toprakeker.unstableweapons.debug.TraceRecorder.enableIfRequested(this);
        CombatListener.cleanOrphans();
        rodModes.all().forEach(RodMode::onEnable);
        getLogger().info("Unstable Weapons ready: weapons " + weapons.ids() + ", rod modes "
                + rodModes.all().stream().map(RodMode::id).toList() + ", rod mode '" + rodModes.current().id() + "'");
    }

    @Override
    public void onDisable() {
        if (rodModes != null) rodModes.all().forEach(RodMode::onDisable);
        com.toprakeker.unstableweapons.menu.Menus.closeAll();
        com.toprakeker.unstableweapons.weapon.extra.WeaponHooks.shutdown();
        Bukkit.getScheduler().cancelTasks(this);
        if (weapons.get("wither") instanceof WitherCannonWeapon w) w.stopAll();
        WitherCannonAccess.LIVE.clear();
        WitherCannonAccess.LANE.clear();
        if (state != null) state.flush();
    }

    private void registerRodModes() {
        rodModes.register(new VanillaRodMode());
        rodModes.register(new UnstableRodMode()); // default: many armed rods per player (rods agent)
    }

    private void registerWeapons() {
        weapons.register(new NukeWeapon());
        weapons.register(new StabWeapon());
        weapons.register(new WolfWeapon());
        weapons.register(new StasisWeapon());
        weapons.register(new RailgunWeapon());
        weapons.register(new WitherCannonWeapon());
        com.toprakeker.unstableweapons.weapon.extra.WeaponHooks.registerWeapons(weapons); // boss, mafia, thorns, totems, magazine
    }
}
