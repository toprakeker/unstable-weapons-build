package com.toprakeker.unstableweapons.weapon.wither;

import com.toprakeker.unstableweapons.UnstableWeapons; // UW: was WitherCannonMod.LOG
import com.toprakeker.unstableweapons.common.wither.DomePath; // UW: DomePath lives in common (same code)

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * config/withercannon.json; missing keys keep their defaults.
 * Copied from Orbital Wither Cannon 1.0.8 (fabric/.../withercannon/CannonConfig.java); every changed line is marked UW.
 * Unstable Weapons fills the fields from its withercannon settings ({@link WitherCannon#config}); {@link #load()}
 * only reads an old withercannon.json once to import its values.
 */
public final class CannonConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Bowl opening: angle of the outer edge from straight down (degrees). Fixed, the shape is tuned to it. */
    public static final double MAX_ANGLE_DEG = 55.0;
    /** The next salvo fires this many ticks before the previous one lands. */
    public static final int LEAD_TICKS = 6;

    /** Salvos per rod. */
    public int shots = 10;
    /** Skulls per salvo at the default radius; other radii scale this to keep the same density. */
    public int skulls = 1500;
    /** Default landing radius of the rim skulls (blocks); /withercannon give can override it per rod. */
    public double radius = 57.0;
    /** Ticks until the rim skulls land at the default radius; sets the skull speed for every radius. */
    public int flightTicks = 100;
    /** Most cannon skulls flying at once (all cannons together). Over it, salvos spawn fewer skulls. */
    public int maxLiveSkulls = 4000;
    /** Extra explosion where each skull explodes, on top of the skull's own blast (TNT is 4). 0 turns it off. */
    public float extraBlastPower = 2.0f;
    /** Max aim distance in blocks. */
    public double range = 400.0;

    public static CannonConfig load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("withercannon.json");
        CannonConfig cfg = new CannonConfig();
        if (Files.exists(path)) {
            try (Reader r = Files.newBufferedReader(path)) {
                CannonConfig read = GSON.fromJson(r, CannonConfig.class);
                if (read != null) cfg = read;
            } catch (IOException | RuntimeException e) {
                UnstableWeapons.LOG.warn("withercannon.json unreadable, using defaults: {}", e.toString());
            }
        }
        cfg.clamp();
        // UW: the clamped file is not written back (the old mod's file is only read)
        return cfg;
    }

    void clamp() { // UW: was private (the glue clamps values from the UW settings the same way)
        shots = Math.max(1, Math.min(100, shots));
        skulls = Math.max(1, Math.min(1500, skulls));
        radius = Math.max(4, Math.min(200, radius));
        flightTicks = Math.max(5, Math.min(400, flightTicks));
        range = Math.max(8, Math.min(1024, range));
        extraBlastPower = Math.max(0f, Math.min(20f, extraBlastPower));
        maxLiveSkulls = Math.max(0, Math.min(50000, maxLiveSkulls));
    }

    /** Apex height that makes the rim land at {@code r}. */
    public double heightFor(double r) {
        return r / Math.tan(Math.toRadians(MAX_ANGLE_DEG));
    }

    /** Skull speed (blocks/tick), fixed by the default radius and flightTicks. */
    public double speed() {
        return DomePath.speedFor(heightFor(radius), MAX_ANGLE_DEG, flightTicks);
    }

    /** Skulls per salvo for radius {@code r}, keeping the default density. */
    public int skullsFor(double r) {
        double scaled = skulls * (r / radius) * (r / radius);
        return (int) Math.max(20, Math.min(2500, Math.round(scaled)));
    }
}
