package com.toprakeker.unstableweapons.weapon.wither;

import com.toprakeker.unstableweapons.common.config.ArsenalConfig;
import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.wither.WitherCannonMigration;
import com.toprakeker.unstableweapons.common.wither.WitherType;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/**
 * Glue between Unstable Weapons and the Orbital Wither Cannon 1.0.8 Paper code copied into this package
 * ({@link Strike}, {@link CannonSettings}, {@link CannonLimits}, {@link SkullPush}): the strike list
 * WitherCannonPlugin kept, its fire / stop rules, the settings -> CannonSettings mapping and the one-time import of
 * an old plugins/WitherCannon/config.yml.
 */
public final class WitherCannon {

    private final List<Strike> strikes = new ArrayList<>();

    /**
     * The 1.0.8 settings object for one strike, built through its own constructor (same clamping, skulls 1-2500 as in
     * 1.0.8 Paper). The reference radius (skull speed and density) is the server's {@code radius}; every other value
     * may come from per-item overrides ({@code effective}).
     */
    static CannonSettings config(Settings system, Settings effective) {
        YamlConfiguration c = new YamlConfiguration();
        c.set("shots", effective.getInt("shots"));
        c.set("skulls", effective.getInt("skulls"));
        c.set("radius", system.getDouble("radius"));
        c.set("flightTicks", effective.getInt("flightTicks"));
        c.set("maxLiveSkulls", effective.getInt("maxLiveSkulls"));
        c.set("extraBlastPower", effective.getDouble("extraBlastPower"));
        c.set("range", effective.getDouble("range"));
        return new CannonSettings(c);
    }

    /**
     * WitherCannonPlugin.fireCommand / fire with the settings of {@link #config}: 0 (or less) = the default radius / shots, radius clamped to 4-200.
     * @return skulls per salvo of this strike
     */
    public int fire(World world, Vector target, Player owner, Settings system, Settings effective, double radiusIn,
                    int shotsIn, WitherType type, Logger log) {
        CannonSettings cfg = config(system, effective);
        double radius = radiusIn <= 0 ? cfg.radius : Math.max(4, Math.min(200, radiusIn));
        int shots = shotsIn <= 0 ? cfg.shots : Math.max(1, Math.min(100, shotsIn));
        strikes.add(new Strike(world, target, owner, cfg, radius, shots, log, type));
        return cfg.skullsFor(radius);
    }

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

    /** plugins/WitherCannon/config.yml of Orbital Wither Cannon, read by the copied 1.0.8 code; null when absent. */
    public static Map<String, Object> readOldConfig(File pluginsDir) {
        File f = new File(new File(pluginsDir, "WitherCannon"), "config.yml");
        if (!f.isFile()) return null;
        CannonSettings c = new CannonSettings(YamlConfiguration.loadConfiguration(f));
        return WitherCannonMigration.values(c.shots, c.skulls, c.radius, c.flightTicks, c.maxLiveSkulls,
                c.extraBlastPower, c.range);
    }

    /** Imports WitherCannon/config.yml once per server. @return true when the config changed */
    public static boolean migrate(ArsenalConfig config, File pluginsDir, Logger log) {
        if (config.migrations().contains(WitherCannonMigration.MARKER)) return false;
        Map<String, Object> old = readOldConfig(pluginsDir);
        if (old == null) return false;
        Settings system = config.system(ArsenalSchemas.WITHER_CANNON);
        List<String> notes = WitherCannonMigration.importWitherCannon(system, old);
        config.migrations().add(WitherCannonMigration.MARKER);
        log.info("WitherCannon/config.yml (Orbital Wither Cannon) imported once: " + old);
        for (String n : notes) log.info(n);
        return true;
    }
}
