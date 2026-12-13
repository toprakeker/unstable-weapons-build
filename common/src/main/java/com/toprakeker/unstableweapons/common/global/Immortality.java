package com.toprakeker.unstableweapons.common.global;

/**
 * Smart Immortality (/oconfig immortality add|remove|list): damage never takes an immortal player below half a
 * heart. When the player holds a death protector (Totem of Undying) and the hit would be lethal, nothing is changed,
 * so the totem pops the vanilla way. Damage that bypasses invulnerability (/kill, the void) is never clamped,
 * otherwise an immortal player in the void could never leave it and admins could not /kill.
 */
public final class Immortality {

    /** Half a heart, in health points. */
    public static final double FLOOR = 1.0;

    private Immortality() {
    }

    /**
     * @param healthAfter health once the hit has been applied (may be 0 or negative for a lethal hit)
     * @param holdsTotem  a death protector is in the main or off hand
     * @param bypass      the damage type bypasses invulnerability (generic_kill, out_of_world)
     * @return the health to force, or NaN to leave vanilla alone
     */
    public static double clampedHealth(double healthAfter, boolean holdsTotem, boolean bypass) {
        if (bypass || Double.isNaN(healthAfter) || healthAfter >= FLOOR) return Double.NaN;
        if (healthAfter <= 0 && holdsTotem) return Double.NaN; // the totem pops instead
        return FLOOR;
    }

    /**
     * Same rule in the "before the hit" form (Paper's damage event).
     * @return true when the hit must be replaced by "health = FLOOR"
     */
    public static boolean mustClamp(double health, double damageToHealth, boolean holdsTotem, boolean bypass) {
        return !Double.isNaN(clampedHealth(health - damageToHealth, holdsTotem, bypass));
    }
}
