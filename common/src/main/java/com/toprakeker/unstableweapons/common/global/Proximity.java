package com.toprakeker.unstableweapons.common.global;

/**
 * Proximity messages (/oconfig messages proximity, range): chat, join / leave and death messages only reach
 * players in the same dimension within the range of the player the message is about (the sender, the player who
 * joined / left / died). That player always gets it. Messages without a player (console /say) are not limited.
 */
public final class Proximity {

    private Proximity() {
    }

    /**
     * @param self        the recipient is the subject itself
     * @param sameWorld   recipient and subject are in the same dimension
     * @param distanceSq  squared distance between them
     */
    public static boolean reaches(boolean enabled, boolean self, boolean sameWorld, double distanceSq, double range) {
        if (!enabled || self) return true;
        return sameWorld && distanceSq <= range * range;
    }

    /** Vanilla translation keys of the join / leave lines. */
    public static boolean isJoinLeaveKey(String key) {
        return key != null && (key.startsWith("multiplayer.player.joined") || key.equals("multiplayer.player.left"));
    }

    /** Vanilla death message keys start with "death.". */
    public static boolean isDeathKey(String key) {
        return key != null && key.startsWith("death.");
    }
}
