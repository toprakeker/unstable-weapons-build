package com.toprakeker.unstableweapons.common.airdefense;

import java.util.Random;

/**
 * Air Defense geometry and damage rules, platform independent. TNT physics are vanilla's: every tick gravity 0.04
 * is added, the TNT moves, then its speed is multiplied by 0.98.
 */
public final class AirDefenseMath {

    public static final double DRAG = 0.98;
    public static final double GRAVITY = 0.04;

    private AirDefenseMath() {
    }

    /** One TNT: launch velocity, flight ticks, and where it explodes (offset from the launch point). */
    public record Shot(double vx, double vy, double vz, int ticks, double dx, double dy, double dz) {
    }

    /** Picks the next TNT of a fountain. */
    public static Shot pick(AirDefenseSettings.Params p, Random rng) {
        double sp = p.speedMin() + rng.nextDouble() * (p.speedMax() - p.speedMin());
        if (!p.grid()) {
            double coneRad = Math.toRadians(p.cone());
            double cosT = 1 - rng.nextDouble() * (1 - Math.cos(coneRad)); // uniform on the spherical cap
            double sinT = Math.sqrt(Math.max(0, 1 - cosT * cosT));
            double phi = rng.nextDouble() * Math.PI * 2;
            double vx = sinT * Math.cos(phi) * sp, vy = cosT * sp, vz = sinT * Math.sin(phi) * sp;
            int n = p.fuseMin() + rng.nextInt(p.fuseMax() - p.fuseMin() + 1);
            double[] end = simulate(vx, vy, vz, n);
            return new Shot(vx, vy, vz, n, end[0], end[1], end[2]);
        }
        double[] d = gridCell(p, rng);
        double len = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
        int n = (int) Math.round(len / sp);
        n = Math.max(p.fuseMin(), Math.min(p.fuseMax(), Math.max(1, n)));
        double[] v = aim(d[0], d[1], d[2], n);
        return new Shot(v[0], v[1], v[2], n, d[0], d[1], d[2]);
    }

    /**
     * Random cell of the jittered 1-block grid inside the cloud: horizontal distance <= radius, height between
     * minAlt and maxAlt, inside the launch cone (12 tries, else the last pick).
     */
    static double[] gridCell(AirDefenseSettings.Params p, Random rng) {
        double r = p.radius();
        double lo = p.minAlt(), hi = p.maxAlt();
        double tanCone = Math.tan(Math.toRadians(Math.max(1, Math.min(89, p.cone()))));
        double[] best = null;
        for (int tries = 0; tries < 12; tries++) {
            int dx = (int) Math.round((rng.nextDouble() * 2 - 1) * r);
            int dz = (int) Math.round((rng.nextDouble() * 2 - 1) * r);
            int dy = (int) Math.round(lo + rng.nextDouble() * (hi - lo));
            best = new double[] {dx + jitter(rng), Math.max(0.5, dy + jitter(rng)), dz + jitter(rng)};
            double h = Math.hypot(best[0], best[2]);
            if (h <= r && h <= best[1] * tanCone) return best;
        }
        // rare: pull the last pick in, so the cloud never leaves its radius or the cone
        double h = Math.hypot(best[0], best[2]);
        double max = Math.min(r, best[1] * tanCone);
        if (h > max && h > 0) {
            best[0] *= max / h;
            best[2] *= max / h;
        }
        return best;
    }

    private static double jitter(Random rng) {
        return (rng.nextDouble() - 0.5) * 0.7;
    }

    /** Launch velocity that puts a TNT at offset d after n ticks of vanilla TNT physics. */
    public static double[] aim(double dx, double dy, double dz, int n) {
        double s = 0, b = 0, u = -GRAVITY, dk = 1;
        for (int k = 0; k < n; k++) {
            s += dk;
            dk *= DRAG;
            b += u;
            u = u * DRAG - GRAVITY;
        }
        return new double[] {dx / s, (dy - b) / s, dz / s};
    }

    /** Offset of a TNT after n ticks of vanilla physics. */
    public static double[] simulate(double vx, double vy, double vz, int n) {
        double x = 0, y = 0, z = 0;
        for (int k = 0; k < n; k++) {
            vy -= GRAVITY;
            x += vx;
            y += vy;
            z += vz;
            vx *= DRAG;
            vy *= DRAG;
            vz *= DRAG;
        }
        return new double[] {x, y, z};
    }

    // ------------------------------------------------------------------ damage rules

    /**
     * Who a blast hurts. {@code airborne}: gliding, or off the ground and not in water (standing players, also the
     * shooter at the launch point, are safe); {@code gliding}: elytra flyers only; {@code all}; {@code none}.
     * Ownership and teams are {@link #shielded}.
     */
    public static boolean hurts(String hurt, boolean gliding, boolean onGround, boolean inWater) {
        return switch (hurt) {
            case "all" -> true;
            case "none" -> false;
            case "gliding" -> gliding;
            default -> gliding || (!onGround && !inWater);
        };
    }

    /**
     * Spared whatever the hurt rule says: the shooter ({@code protectShooter}) and, with {@code protectTeam}, every
     * other member of the shooter's scoreboard team.
     */
    public static boolean shielded(boolean protectShooter, boolean protectTeam, boolean isShooter, boolean sameTeam) {
        return (protectShooter && isShooter) || (protectTeam && sameTeam && !isShooter);
    }

    /** Blast damage with the damageScale setting on top of the vanilla number. */
    public static float scaledDamage(float power, double dist, double exposure, double scale) {
        return (float) (damage(power, dist, exposure) * Math.max(0, scale));
    }

    /** Reach of a blast (vanilla: twice the power). */
    public static double reach(float power) {
        return power * 2.0;
    }

    /** Vanilla explosion damage at distance {@code dist} with {@code exposure} (0..1); 0 outside the reach. */
    public static float damage(float power, double dist, double exposure) {
        double f = reach(power);
        if (f <= 0 || dist > f) return 0;
        double e = (1.0 - dist / f) * exposure;
        return (float) ((e * e + e) / 2.0 * 7.0 * f + 1.0);
    }

    /** Vanilla knockback strength (times the knockback setting). */
    public static double knockback(float power, double dist, double exposure, double mult) {
        double f = reach(power);
        if (f <= 0 || dist > f) return 0;
        return (1.0 - dist / f) * exposure * mult;
    }

    /** Is the line from a point to the blast free of blocks? */
    @FunctionalInterface
    public interface Ray {
        boolean clear(double x, double y, double z, double toX, double toY, double toZ);
    }

    /** Vanilla exposure: share of a grid of points on the box that sees the blast. */
    public static double exposure(double minX, double minY, double minZ, double maxX, double maxY, double maxZ,
                                  double sx, double sy, double sz, Ray ray) {
        double d = 1.0 / ((maxX - minX) * 2.0 + 1.0);
        double e = 1.0 / ((maxY - minY) * 2.0 + 1.0);
        double f = 1.0 / ((maxZ - minZ) * 2.0 + 1.0);
        double g = (1.0 - Math.floor(1.0 / d) * d) / 2.0;
        double h = (1.0 - Math.floor(1.0 / f) * f) / 2.0;
        if (d < 0 || e < 0 || f < 0) return 0;
        int seen = 0, all = 0;
        for (double k = 0; k <= 1.0; k += d) {
            for (double l = 0; l <= 1.0; l += e) {
                for (double m = 0; m <= 1.0; m += f) {
                    double x = minX + k * (maxX - minX) + g;
                    double y = minY + l * (maxY - minY);
                    double z = minZ + m * (maxZ - minZ) + h;
                    if (ray.clear(x, y, z, sx, sy, sz)) seen++;
                    all++;
                }
            }
        }
        return all == 0 ? 0 : (double) seen / all;
    }
}
