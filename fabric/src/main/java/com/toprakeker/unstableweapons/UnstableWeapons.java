package com.toprakeker.unstableweapons;

import com.toprakeker.unstableweapons.compat.Events;
import com.toprakeker.unstableweapons.command.OConfigCommand;
import com.toprakeker.unstableweapons.command.OrbitalCommand;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.TotemLockout;
import com.toprakeker.unstableweapons.common.config.ArsenalConfig;
import com.toprakeker.unstableweapons.core.ConfigFile;
import com.toprakeker.unstableweapons.core.Permissions;
import com.toprakeker.unstableweapons.core.Scheduler;
import com.toprakeker.unstableweapons.death.DeathHandler;
import com.toprakeker.unstableweapons.debug.TraceRecorder;
import com.toprakeker.unstableweapons.rod.RodHandler;
import com.toprakeker.unstableweapons.rod.RodMode;
import com.toprakeker.unstableweapons.rod.Profiles;
import com.toprakeker.unstableweapons.rod.RodModes;
import com.toprakeker.unstableweapons.rod.UnstableRodMode;
import com.toprakeker.unstableweapons.rod.VanillaRodMode;
import com.toprakeker.unstableweapons.weapon.NukeWeapon;
import com.toprakeker.unstableweapons.weapon.RailgunWeapon;
import com.toprakeker.unstableweapons.weapon.StabWeapon;
import com.toprakeker.unstableweapons.weapon.StasisWeapon;
import com.toprakeker.unstableweapons.weapon.WeaponRegistry;
import com.toprakeker.unstableweapons.weapon.WitherCannonWeapon;
import com.toprakeker.unstableweapons.weapon.WolfWeapon;
import com.toprakeker.unstableweapons.weapon.stab.StabBlastSim;
import com.toprakeker.unstableweapons.weapon.wither.WitherCannonAccess;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Unstable Weapons (Fabric). Wiring only; see ARCHITECTURE.md. Order matters: rod modes and weapons are
 * registered before the config is loaded (their ids are valid setting values), commands after.
 */
public final class UnstableWeapons implements ModInitializer {

    public static final Logger LOG = LoggerFactory.getLogger(ArsenalIds.MOD_ID);

    private static UnstableWeapons instance;

    private final Scheduler scheduler = new Scheduler();
    private final WeaponRegistry weapons = new WeaponRegistry();
    private final Permissions permissions = new Permissions();
    private final Profiles profiles = new Profiles();
    private ConfigFile configFile;
    private RodModes rodModes;

    public static UnstableWeapons get() {
        return instance;
    }

    public ArsenalConfig config() {
        return configFile.config();
    }

    public ConfigFile configFile() {
        return configFile;
    }

    public Scheduler scheduler() {
        return scheduler;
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
    public void onInitialize() {
        instance = this;
        configFile = new ConfigFile();
        rodModes = new RodModes(() -> config().global().getString("rod"));
        registerRodModes();
        registerWeapons();
        configFile.load();

        RodHandler rods = new RodHandler();
        DeathHandler deaths = new DeathHandler();
        WitherCannonWeapon wither = (WitherCannonWeapon) weapons.get("wither");

        com.toprakeker.unstableweapons.weapon.extra.WeaponHooks.init(); // before RodHandler: hook memory, weapon ticks
        Events.useItem(rods::onUse);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            TotemLockout.tick();
            scheduler.tick(server);
            wither.tick();
            for (RodMode m : rodModes.all()) m.tick(server);
            StabBlastSim.endTick();
        });
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            profiles.clear();
            rodModes.all().forEach(m -> m.onServerStarted(server));
            // version-port check (-Dunstableweapons.mixinAudit=true): apply every mixin now, so a target that
            // changed in this Minecraft version fails at boot instead of the first time its class loads
            if (Boolean.getBoolean("unstableweapons.mixinAudit")) {
                org.spongepowered.asm.mixin.MixinEnvironment.getCurrentEnvironment().audit();
                LOG.info("mixin audit done");
            }
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            rodModes.all().forEach(m -> m.onServerStopping(server));
            scheduler.clear();
            wither.stopAll();
        });
        // stab TNT and cannon skulls skip the 0.5 s hurt cooldown so every blast / skull counts,
        // except for 10 ticks after a totem popped on that entity (at most one totem every 0.5 s)
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            var direct = source.getSource();
            if (direct == null || TotemLockout.locked(entity.getUuid())) return true;
            boolean stab = direct.getCommandTags().contains(ArsenalIds.STAB_TAG)
                    && config().system("osc").getBool("stab.ignoreHurtCooldown");
            if (stab || WitherCannonAccess.isCannonSkull(direct)) entity.timeUntilRegen = 0;
            return true;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayerEntity sp) deaths.onDeath(sp, source);
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> {
            OrbitalCommand.register(dispatcher);
            OConfigCommand.register(dispatcher);
        });
        com.toprakeker.unstableweapons.global.Globals.register();
        com.toprakeker.unstableweapons.menu.Menus.init(); // chest GUI: menu sessions, Weapon Menu star
        TraceRecorder.enableIfRequested();
        LOG.info("Unstable Weapons ready: weapons {}, rod modes {}, rod mode '{}'", weapons.ids(),
                rodModes.all().stream().map(RodMode::id).toList(), rodModes.current().id());
    }

    /** Rod modes: vanilla first; "unstable" (default, many armed rods per player) by the rods agent. */
    private void registerRodModes() {
        rodModes.register(new VanillaRodMode());
        rodModes.register(new UnstableRodMode());
    }

    /** Built-in weapons. New weapons: one register line here (plus a settings schema in common ArsenalSchemas). */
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
