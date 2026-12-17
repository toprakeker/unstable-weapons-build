package com.toprakeker.unstableweapons.common.resonator;

/**
 * Who a Sonic Resonator pulse hits: everyone under its sky ring. There is no target selection: a living entity is hit
 * when both hold:
 * <ul>
 *   <li>its horizontal distance to the strike centre is at most the radius ({@link #underCircle}), and</li>
 *   <li>its feet (entity y, the bottom of its bounding box) are strictly below the ring's y ({@link #belowRing}):
 *       {@link #ringY} = the target block's top face + {@value #RING_HEIGHT}, the same y the cyan charge ring is
 *       drawn at.</li>
 * </ul>
 * Everything below the ring down to the world bottom is hit (flying players under the ring, the shooter and the
 * shooter's team included); anyone standing on or above the ring's plane is safe. The rule is checked when a pulse
 * scans and again when its shell reaches the target, so climbing above the ring in time escapes. Creative / spectator
 * players and armor stands are not special-cased: vanilla's own damage rules decide whether sonic_boom hurts them
 * (it does not).
 */
public final class ResonatorRules {

    /** Height of the sky ring above the target block's top face (the visuals and the hit rule both use it). */
    public static final double RING_HEIGHT = 19;

    /** Bottom of the column a pulse scans: vanilla keeps every entity within +-20,000,000 blocks of height. */
    public static final double COLUMN_MIN_Y = -20_000_000;

    private ResonatorRules() {
    }

    /** The y of the sky ring for a strike whose target block's top face is at {@code centreY}. */
    public static double ringY(double centreY) {
        return centreY + RING_HEIGHT;
    }

    /** Horizontal distance from the strike centre (decides the circle and when the shell gets there). */
    public static double horizontalDistance(double ex, double ez, double cx, double cz) {
        double dx = ex - cx, dz = ez - cz;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Under the circle: horizontal distance <= radius. */
    public static boolean underCircle(double ex, double ez, double cx, double cz, double radius) {
        double dx = ex - cx, dz = ez - cz;
        return dx * dx + dz * dz <= radius * radius;
    }

    /** Below the ring: the entity's feet are strictly below the ring's y (standing on the ring's plane is safe). */
    public static boolean belowRing(double feetY, double ringY) {
        return feetY < ringY;
    }

    /** The whole rule: under the circle and below the ring. */
    public static boolean hits(double ex, double feetY, double ez, double cx, double cz, double radius, double ringY) {
        return underCircle(ex, ez, cx, cz, radius) && belowRing(feetY, ringY);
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
