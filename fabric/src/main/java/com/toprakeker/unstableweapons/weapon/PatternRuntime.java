package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.common.pattern.StabQueue;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.TntEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.Vec3d;

/**
 * Per-tick work of the nuke / stab patterns: TNT velocity kicks (set once a TNT has moved {@code age} times, counted
 * by its fuse) and the stab column queue with its TNT-per-tick budget. Registers its own tick / stop hooks the first
 * time it is used.
 */
public final class PatternRuntime {

    private record Kick(TntEntity tnt, int kickAtFuse, Vec3d velocity) {
    }

    private static final List<Kick> KICKS = new ArrayList<>();
    private static final StabQueue STABS = new StabQueue();
    private static boolean hooked;

    private PatternRuntime() {
    }

    private static synchronized void hook() {
        if (hooked) return;
        hooked = true;
        ServerTickEvents.END_SERVER_TICK.register(PatternRuntime::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> clear());
    }

    /**
     * Overwrite the velocity of {@code tnt} right before its {@code age}-th move (after {@code age - 1} moves, counted
     * by its fuse, which started at {@code fuse}).
     */
    public static void kick(TntEntity tnt, int fuse, int age, Vec3d velocity) {
        hook();
        if (age <= 1) {
            tnt.setVelocity(velocity);
            return;
        }
        KICKS.add(new Kick(tnt, fuse - (age - 1), velocity));
    }

    public static StabQueue stabQueue() {
        hook();
        return STABS;
    }

    public static void tick(MinecraftServer server) {
        if (!KICKS.isEmpty()) {
            for (Iterator<Kick> it = KICKS.iterator(); it.hasNext(); ) {
                Kick k = it.next();
                if (k.tnt.isRemoved()) {
                    it.remove();
                } else if (k.tnt.getFuse() <= k.kickAtFuse) {
                    k.tnt.setVelocity(k.velocity);
                    k.tnt.velocityDirty = true;
                    it.remove();
                }
            }
        }
        STABS.tick(server.getTicks());
    }

    public static void clear() {
        KICKS.clear();
        STABS.clear();
    }
}
