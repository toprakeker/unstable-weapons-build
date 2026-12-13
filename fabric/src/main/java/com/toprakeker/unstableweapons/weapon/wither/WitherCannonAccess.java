package com.toprakeker.unstableweapons.weapon.wither;

import com.toprakeker.unstableweapons.common.ArsenalIds;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.entity.Entity;

/** Shared state the mixins can reach without loading the mod class (from Orbital Wither Cannon). */
public final class WitherCannonAccess {

    /** Cannon skulls owned by a running strike. */
    public static final Set<UUID> LIVE = new HashSet<>();

    /** Entity ids of flying cannon skulls: clients get their exact position each tick and no velocity. */
    public static final Set<Integer> CLIENT_STILL = new HashSet<>();

    private WitherCannonAccess() {
    }

    public static boolean isCannonSkull(Entity e) {
        return e != null && e.getCommandTags().contains(ArsenalIds.WITHER_SKULL_TAG);
    }
}
