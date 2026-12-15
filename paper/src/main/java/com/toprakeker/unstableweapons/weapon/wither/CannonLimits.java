package com.toprakeker.unstableweapons.weapon.wither;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Server-wide state shared by every running strike (protects the server when many cannons fire).
 * Copied from Orbital Wither Cannon 1.0.8 (paper/.../withercannon/CannonLimits.java), unchanged but the package;
 * {@link WitherCannonAccess} exposes LIVE / LANE to the rest of the plugin.
 */
final class CannonLimits {

    /** Cannon skulls owned by a running strike. Anything tagged but not in here is an orphan. */
    static final Set<UUID> LIVE = new HashSet<>();

    /** Lane velocity of every live cannon skull; restored right after any explosion pushes it. */
    static final java.util.Map<UUID, org.bukkit.util.Vector> LANE = new java.util.HashMap<>();

    /** True while the plugin's own extra blast runs. */
    static boolean extraBlast;

    private CannonLimits() {
    }
}
