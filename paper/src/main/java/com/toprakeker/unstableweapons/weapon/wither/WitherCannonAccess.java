package com.toprakeker.unstableweapons.weapon.wither;

import com.toprakeker.unstableweapons.common.ArsenalIds;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.entity.Entity;
import org.bukkit.util.Vector;

/** Server-wide wither cannon state for the rest of the plugin (CannonLimits of Orbital Wither Cannon 1.0.8). */
public final class WitherCannonAccess {

    /** Cannon skulls owned by a running strike (the copied 1.0.8 {@link CannonLimits#LIVE}). */
    public static final Set<UUID> LIVE = CannonLimits.LIVE;

    /** Lane velocity of every live cannon skull (the copied 1.0.8 {@link CannonLimits#LANE}). */
    public static final Map<UUID, Vector> LANE = CannonLimits.LANE;

    private WitherCannonAccess() {
    }

    public static boolean isCannon(Entity e) {
        return e != null && e.getScoreboardTags().contains(ArsenalIds.WITHER_SKULL_TAG);
    }
}
