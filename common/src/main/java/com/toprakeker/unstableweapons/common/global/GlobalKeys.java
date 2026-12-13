package com.toprakeker.unstableweapons.common.global;

/**
 * Names of the global (/oconfig) settings and state the globals features read. Declared in ArsenalSchemas.GLOBAL;
 * the constants only keep the platform code free of string typos.
 */
public final class GlobalKeys {

    public static final String PERFORMANCE_MODE = "performanceMode";
    public static final String ORBITAL_OWNERSHIP = "orbitalOwnership";
    public static final String PEARL_DISAPPEAR = "pearl.disappear";
    public static final String DEATH_SOUND = "death.sound";
    public static final String DEATH_KICK = "death.kick";
    public static final String PROXIMITY = "messages.proximity";
    public static final String PROXIMITY_RANGE = "messages.proximity.range";

    /** Inside the ArsenalState "global" section: immortal players, uuid -> last known name. */
    public static final String IMMORTAL = "immortal";

    /** Kick reason of death.kick. */
    public static final String DEATH_KICK_MESSAGE = "You died.";

    private GlobalKeys() {
    }
}
