package com.toprakeker.unstableweapons.common.resonator;

/** Who a Sonic Resonator pulse may hit (pure rule, both platforms call it for every candidate). */
public final class ResonatorRules {

    private ResonatorRules() {
    }

    /**
     * @param isPlayer            the candidate is a player
     * @param creativeOrSpectator a player in creative / spectator (sonic_boom does not hurt them anyway)
     * @param armorStand          armor stands (living entities, but decoration)
     * @param isShooter           the candidate fired the strike: always spared
     * @param sameTeam            the candidate is in the shooter's scoreboard team (both teams non-null)
     */
    public static boolean eligible(boolean isPlayer, boolean creativeOrSpectator, boolean armorStand, boolean isShooter,
                                   boolean sameTeam, ResonatorSettings.Params p) {
        if (isShooter || armorStand) return false;
        if (p.excludeTeam() && sameTeam) return false;
        if (isPlayer) return p.players() && !creativeOrSpectator;
        return p.mobs();
    }

    /** Horizontal-and-squashed distance of the dome shell (the hemisphere is squashed to {@code domeH} in height). */
    public static double shellDistance(double ex, double ey, double ez, double cx, double cy, double cz, double domeH) {
        double dx = ex - cx, dz = ez - cz, dy = (ey + 1 - (cy + 0.9)) / domeH;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
