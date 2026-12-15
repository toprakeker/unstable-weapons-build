package com.toprakeker.unstableweapons.weapon.wither;

import com.toprakeker.unstableweapons.common.ArsenalIds;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.entity.Entity;
import org.bukkit.util.Vector;

/** Server-wide wither cannon state (was CannonLimits in Orbital Wither Cannon). */
public final class WitherCannonAccess {

    /** Cannon skulls owned by a running strike. Anything tagged but not in here is an orphan. */
    public static final Set<UUID> LIVE = new HashSet<>();

    /** Lane velocity of every live cannon skull; restored right after any explosion pushes it. */
    public static final Map<UUID, Vector> LANE = new HashMap<>();

    private WitherCannonAccess() {
    }

    public static boolean isCannon(Entity e) {
        return e != null && e.getScoreboardTags().contains(ArsenalIds.WITHER_SKULL_TAG);
    }
}
