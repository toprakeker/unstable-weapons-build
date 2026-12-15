package com.toprakeker.unstableweapons.weapon.wither;

import com.toprakeker.unstableweapons.common.wither.DomePath; // UW: DomePath lives in common (same code)

import org.bukkit.configuration.file.FileConfiguration;

/**
 * Values from config.yml, clamped to safe ranges.
 * Copied from Orbital Wither Cannon 1.0.8 (paper/.../withercannon/CannonSettings.java); every changed line is marked UW.
 * Unstable Weapons builds the FileConfiguration from its withercannon settings ({@link WitherCannon#config}).
 */
final class CannonSettings {

    /** Bowl opening: angle of the rim skulls from straight down (degrees). Fixed, the shape is tuned to it. */
    static final double MAX_ANGLE_DEG = 55.0;
    /** The next salvo fires this many ticks before the previous one lands. */
    static final int LEAD_TICKS = 6;

    final int shots;
    final int skulls;
    final double radius;
    final int flightTicks;
    final float extraBlastPower;
    final int maxLiveSkulls;
    final double range;

    CannonSettings(FileConfiguration c) {
        shots = clamp(c.getInt("shots", 10), 1, 100);
        skulls = clamp(c.getInt("skulls", 1500), 1, 2500);
        radius = clamp(c.getDouble("radius", 57.0), 4, 200);
        flightTicks = clamp(c.getInt("flightTicks", 100), 5, 400);
        maxLiveSkulls = clamp(c.getInt("maxLiveSkulls", 4000), 0, 50000);
        range = clamp(c.getDouble("range", 400.0), 8, 1024);
        extraBlastPower = (float) clamp(c.getDouble("extraBlastPower", 2.0), 0, 20);
    }

    /** Apex height that makes the rim land at {@code r}. */
    double heightFor(double r) {
        return r / Math.tan(Math.toRadians(MAX_ANGLE_DEG));
    }

    /** Skull speed (blocks/tick), fixed by the default radius and flightTicks. */
    double speed() {
        return DomePath.speedFor(heightFor(radius), MAX_ANGLE_DEG, flightTicks);
    }

    /** Skulls per salvo for radius {@code r}, keeping the default density. */
    int skullsFor(double r) {
        double scaled = skulls * (r / radius) * (r / radius);
        return (int) Math.max(20, Math.min(2500, Math.round(scaled)));
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
