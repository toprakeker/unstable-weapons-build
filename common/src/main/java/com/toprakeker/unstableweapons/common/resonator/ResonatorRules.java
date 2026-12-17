package com.toprakeker.unstableweapons.common.resonator;

/**
 * Who a Sonic Resonator pulse hits: everyone under its circle. There is no target selection: every living entity
 * whose horizontal distance to the strike centre is at most the radius is hit, at any height (flying, elytra,
 * pearls high above), the shooter and the shooter's team included. Creative / spectator players and armor stands
 * are not special-cased: vanilla's own damage rules decide whether sonic_boom hurts them (it does not).
 */
public final class ResonatorRules {

    /** The column a pulse scans: vanilla keeps every entity within +-20,000,000 blocks of height (teleport limit). */
    public static final double COLUMN_MIN_Y = -20_000_000, COLUMN_MAX_Y = 20_000_000;

    private ResonatorRules() {
    }

    /** Horizontal distance from the strike centre (the only thing that decides a hit and when the shell gets there). */
    public static double horizontalDistance(double ex, double ez, double cx, double cz) {
        double dx = ex - cx, dz = ez - cz;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Under the circle: horizontal distance <= radius, whatever the height. */
    public static boolean underCircle(double ex, double ez, double cx, double cz, double radius) {
        double dx = ex - cx, dz = ez - cz;
        return dx * dx + dz * dz <= radius * radius;
    }

    /**
     * Whether the damage names the shooter as its attacker. Not for the shooter itself and its teammates: vanilla
     * spares a player from its own and its team's attacks (pvp off / friendlyFire false), and the resonator hits them
     * all the same; they get an attacker-less sonic_boom instead.
     *
     * @param victimIsPlayer only players have vanilla's team / pvp check
     * @param isShooter      the victim fired the strike
     * @param sameTeam       the victim is in the shooter's scoreboard team (both teams non-null)
     */
    public static boolean blameShooter(boolean victimIsPlayer, boolean isShooter, boolean sameTeam) {
        if (isShooter) return false;
        return !(victimIsPlayer && sameTeam);
    }
}
