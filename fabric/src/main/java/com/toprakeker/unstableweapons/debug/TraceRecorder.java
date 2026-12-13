package com.toprakeker.unstableweapons.debug;

import com.toprakeker.unstableweapons.UnstableWeapons;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.util.math.Vec3d;

/**
 * Debug aid (TOS), off unless the JVM runs with -Dtoa.trace=true: logs every TNT, wolf and arrow that enters the
 * world, one line each ("TOATRACE ..."), so strikes can be checked tick by tick.
 */
public final class TraceRecorder {

    private TraceRecorder() {
    }

    public static void enableIfRequested() {
        if (!Boolean.getBoolean("toa.trace")) return;
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            String type = entity instanceof TntEntity ? "tnt" : entity instanceof WolfEntity ? "wolf"
                    : entity instanceof ArrowEntity ? "arrow" : null;
            if (type == null) return;
            Vec3d v = entity.getVelocity();
            String extra = entity instanceof TntEntity t ? " fuse=" + t.getFuse() : "";
            UnstableWeapons.LOG.info("TOATRACE tick={} type={} dim={} pos=[{}, {}, {}] motion=[{}, {}, {}] tags={}{}",
                    world.getServer().getTicks(), type, world.getRegistryKey().getValue(),
                    entity.getX(), entity.getY(), entity.getZ(), v.x, v.y, v.z, entity.getCommandTags(), extra);
        });
    }
}
