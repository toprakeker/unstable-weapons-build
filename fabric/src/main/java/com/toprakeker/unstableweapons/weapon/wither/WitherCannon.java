package com.toprakeker.unstableweapons.weapon.wither;

import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.wither.WitherCannonMigration;
import com.toprakeker.unstableweapons.common.wither.WitherType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

/**
 * Glue between Unstable Weapons and the Orbital Wither Cannon 1.0.8 code copied into this package ({@link Strike},
 * {@link CannonConfig}): the strike list WitherCannonMod kept, its fire / stop rules, the settings -> CannonConfig
 * mapping and the one-time import of an old config/withercannon.json.
 */
public final class WitherCannon {

    private final List<Strike> strikes = new ArrayList<>();

    /**
     * The 1.0.8 config object for one strike. The reference radius (skull speed and density) is the server's
     * {@code radius}, as in 1.0.8 where a rod's radius only changed the bowl; every other value may come from
     * per-item overrides ({@code effective}). Clamped like 1.0.8 Fabric (skulls 1-1500).
     */
    public static CannonConfig config(Settings system, Settings effective) {
        CannonConfig c = new CannonConfig();
        c.shots = effective.getInt("shots");
        c.skulls = effective.getInt("skulls");
        c.radius = system.getDouble("radius");
        c.flightTicks = effective.getInt("flightTicks");
        c.maxLiveSkulls = effective.getInt("maxLiveSkulls");
        c.extraBlastPower = effective.getFloat("extraBlastPower");
        c.range = effective.getDouble("range");
        c.clamp();
        return c;
    }

    /**
     * WitherCannonMod.fireAt / fire: 0 (or less) = the default radius / shots, radius at least 4.
     * @return skulls per salvo of this strike
     */
    public int fire(ServerWorld world, Vec3d target, PlayerEntity owner, CannonConfig cfg, double radiusIn, int shotsIn,
                    WitherType type) {
        final double radius = radiusIn <= 0 ? cfg.radius : Math.max(4, radiusIn);
        final int shots = shotsIn <= 0 ? cfg.shots : shotsIn;
        strikes.add(new Strike(world, target, owner, cfg, radius, shots, type));
        return cfg.skullsFor(radius);
    }

    /** END_SERVER_TICK, after TotemLockout.tick (same order as WitherCannonMod). */
    public void tick() {
        if (!strikes.isEmpty()) strikes.removeIf(s -> !s.tick());
    }

    /** /orbital wither stop (1.0.8 /withercannon stop). @return strikes stopped */
    public int stopAll() {
        int n = strikes.size();
        strikes.forEach(Strike::cancel);
        strikes.clear();
        return n;
    }

    /** config/withercannon.json of Orbital Wither Cannon, or null when the server has none. */
    public static Map<String, Object> readOldConfig() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("withercannon.json");
        if (!Files.exists(path)) return null;
        CannonConfig c = CannonConfig.load(); // the copied 1.0.8 reader: missing keys = defaults, clamped
        return WitherCannonMigration.values(c.shots, c.skulls, c.radius, c.flightTicks, c.maxLiveSkulls,
                c.extraBlastPower, c.range);
    }

    /** Imports withercannon.json into {@code system} once per server. @return true when the config changed */
    public static boolean migrate(com.toprakeker.unstableweapons.common.config.ArsenalConfig config) {
        if (config.migrations().contains(WitherCannonMigration.MARKER)) return false;
        Map<String, Object> old = readOldConfig();
        if (old == null) return false;
        Settings system = config.system(com.toprakeker.unstableweapons.common.config.ArsenalSchemas.WITHER_CANNON);
        List<String> notes = WitherCannonMigration.importWitherCannon(system, old);
        config.migrations().add(WitherCannonMigration.MARKER);
        UnstableWeapons.LOG.info("withercannon.json (Orbital Wither Cannon) imported once: {}", old);
        for (String n : notes) UnstableWeapons.LOG.info(n);
        return true;
    }
}
