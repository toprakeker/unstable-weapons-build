package com.toprakeker.unstableweapons.global;

import com.toprakeker.unstableweapons.common.global.GlobalKeys;
import com.toprakeker.unstableweapons.common.global.Performance;
import com.toprakeker.unstableweapons.weapon.wither.WitherCannonAccess;
import net.minecraft.entity.Entity;

/** Performance mode on Fabric: PerformanceExplosionMixin asks {@link #suppressDrops} for every exploding block. */
public final class PerformanceMode {

    private PerformanceMode() {
    }

    public static boolean suppressDrops(Entity exploding) {
        if (exploding == null || !Globals.global().getBool(GlobalKeys.PERFORMANCE_MODE)) return false;
        return Performance.isOrbital(exploding.getCommandTags()) || WitherCannonAccess.isCannonSkull(exploding);
    }
}
