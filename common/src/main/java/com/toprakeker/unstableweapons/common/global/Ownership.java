package com.toprakeker.unstableweapons.common.global;

/**
 * Orbital Ownership (/oconfig orbitalOwnership): every weapon item carries its owner's uuid (the player it was
 * given to / who linked it, else its first user). With the setting enabled, a weapon used by anyone else fires
 * exactly where the owner is looking (the owner's crosshair block in the owner's dimension; weapons that shoot
 * along the shooter's look, i.e. the railgun, are shot from the owner's eyes). When the owner is offline the
 * weapon refuses to fire and is not used up.
 */
public final class Ownership {

    public enum Decision {
        /** fire normally (setting off, no owner recorded, the owner uses it, or no player used it) */
        NORMAL,
        /** fire where the owner is looking */
        REDIRECT,
        /** owner offline: refuse, keep the item */
        OWNER_OFFLINE
    }

    private Ownership() {
    }

    public static Decision decide(boolean enabled, String ownerUuid, String userUuid, boolean ownerOnline) {
        if (!enabled || ownerUuid == null || ownerUuid.isEmpty() || userUuid == null) return Decision.NORMAL;
        if (ownerUuid.equalsIgnoreCase(userUuid)) return Decision.NORMAL;
        return ownerOnline ? Decision.REDIRECT : Decision.OWNER_OFFLINE;
    }

    public static String offlineMessage(String ownerName) {
        return "This weapon is bound to " + (ownerName == null || ownerName.isEmpty() ? "its owner" : ownerName)
                + ", who is offline.";
    }

    public static String noTargetMessage(String ownerName) {
        return (ownerName == null || ownerName.isEmpty() ? "The owner" : ownerName) + " is not looking at a block.";
    }
}
