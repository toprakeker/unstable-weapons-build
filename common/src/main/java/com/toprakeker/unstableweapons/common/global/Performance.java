package com.toprakeker.unstableweapons.common.global;

import java.util.Collection;

/**
 * Performance mode (/oconfig performanceMode): explosions of the mod's own entities (every entity tag starting
 * with "toa_": nuke / stab TNT, cannon skulls, ...) drop no block items. Big strikes otherwise leave thousands of
 * item entities that the server has to tick, merge and despawn.
 */
public final class Performance {

    public static final String TAG_PREFIX = "toa_";

    private Performance() {
    }

    public static boolean isOrbital(Collection<String> entityTags) {
        if (entityTags == null) return false;
        for (String t : entityTags) if (t != null && t.startsWith(TAG_PREFIX)) return true;
        return false;
    }

    public static boolean suppressDrops(boolean performanceMode, Collection<String> entityTags) {
        return performanceMode && isOrbital(entityTags);
    }
}
