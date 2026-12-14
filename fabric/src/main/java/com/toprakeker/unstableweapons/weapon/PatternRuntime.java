package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.common.pattern.StabBudget;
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
    private static final StabBudget BUDGET = new StabBudget();
    private static int cap = 256, targetMs = 45;
    private static long tickStart;
    // stats of the current stab burst (queue busy -> idle), logged when it is done
    private static boolean burstActive;
    private static long burstStartNs, burstTicks;
    private static double burstMaxMs, burstSumMs;
    private static boolean hooked;

    private PatternRuntime() {
    }

    private static synchronized void hook() {
        if (hooked) return;
        hooked = true;
        ServerTickEvents.START_SERVER_TICK.register(s -> tickStart = System.nanoTime());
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

    /** The stab queue; {@code maxPerTick} / {@code targetMs} (settings of the newest strike) bound its budget. */
    public static StabQueue stabQueue(int maxPerTick, int targetMspt) {
        hook();
        if (!STABS.busy()) {
            BUDGET.reset();
            STABS.resetStats();
            burstStartNs = System.nanoTime();
            burstActive = true;
            burstTicks = 0;
            burstMaxMs = burstSumMs = 0;
        }
        cap = maxPerTick;
        targetMs = targetMspt;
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
        if (burstActive) {
            double ms = tickStart == 0 ? 0 : (System.nanoTime() - tickStart) / 1e6;
            burstTicks++;
            burstSumMs += ms;
            burstMaxMs = Math.max(burstMaxMs, ms);
            int budget = BUDGET.update(ms, targetMs, cap);
            if (STABS.busy()) {
                STABS.tick(server.getTicks(), budget, BUDGET.atomicReady());
            } else {
                // the last columns went off in this tick: one line with the cost of the whole strike
                burstActive = false;
                double wall = (System.nanoTime() - burstStartNs) / 1e9;
                com.toprakeker.unstableweapons.UnstableWeapons.LOG.info(String.format(java.util.Locale.ROOT,
                        "stab columns done: %d column(s), %d TNT, %d ticks in %.1f s (%.1f TPS), "
                                + "%.1f ms per tick on average, slowest tick %.0f ms",
                        STABS.columnsDone(), STABS.tntSpawned(), burstTicks, wall, burstTicks / Math.max(wall, 1e-3),
                        burstSumMs / Math.max(1, burstTicks), burstMaxMs));
            }
        }
    }

    public static void clear() {
        KICKS.clear();
        STABS.clear();
        burstActive = false;
    }
}
