package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.common.pattern.StabBudget;
import com.toprakeker.unstableweapons.common.pattern.StabQueue;
import com.toprakeker.unstableweapons.common.pattern.StrikeAudit;
import com.toprakeker.unstableweapons.common.pattern.TntSpawn;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.TntEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * Per-tick work of the nuke / stab patterns: TNT velocity kicks (set once a TNT has moved {@code age} times, counted
 * by its fuse; one entry per TNT entity, so strikes that overlap never touch each other's TNT), the "strike audit"
 * of nuke strikes (osc nuke audit) and the stab column queue with its TNT-per-tick budget. Registers its own tick / stop hooks the first
 * time it is used.
 */
public final class PatternRuntime {

    private record Kick(TntEntity tnt, int kickAtFuse, Vec3d velocity, StrikeAudit audit, int index) {
    }

    /** A nuke strike followed for its "strike audit" line (osc nuke audit). */
    private static final class Audited {
        final StrikeAudit audit;
        final BlockPos target;
        final TntEntity[] tnt;
        final int[] fuse;
        final int shot;
        int live;

        Audited(StrikeAudit audit, BlockPos target, List<TntSpawn> spawns, TntEntity[] tnt, int shot) {
            this.audit = audit;
            this.target = target;
            this.tnt = tnt;
            this.fuse = new int[tnt.length];
            for (int i = 0; i < tnt.length; i++) fuse[i] = spawns.get(i).fuse();
            this.live = tnt.length;
            this.shot = shot;
        }
    }

    private static final Map<Integer, Audited> AUDITS = new LinkedHashMap<>();
    /** The first undisturbed audited strike per pattern label: what later strikes are measured against. */
    private static final Map<String, StrikeAudit> AUDIT_REFS = new HashMap<>();
    private static final Map<BlockPos, Integer> AUDIT_SHOTS = new HashMap<>();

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
        kick(tnt, fuse, age, velocity, null, 0);
    }

    /** @param audit the strike's audit (or null) and the TNT's index in it: gets the velocity that was applied */
    public static void kick(TntEntity tnt, int fuse, int age, Vec3d velocity, StrikeAudit audit, int index) {
        hook();
        if (age <= 1) {
            tnt.setVelocity(velocity);
            if (audit != null) audit.kicked(index, velocity.x, velocity.y, velocity.z);
            return;
        }
        KICKS.add(new Kick(tnt, fuse - (age - 1), velocity, audit, index));
    }

    /** Follow a strike's TNT (all spawned this tick, same order as {@code spawns}) until they are gone. */
    public static void audit(StrikeAudit audit, BlockPos target, List<TntSpawn> spawns, TntEntity[] tnt) {
        hook();
        if (!AUDITS.isEmpty()) {
            audit.markOverlapped();
            for (Audited a : AUDITS.values()) a.audit.markOverlapped();
        }
        BlockPos key = target.toImmutable();
        AUDITS.put(audit.id(), new Audited(audit, key, spawns, tnt, AUDIT_SHOTS.merge(key, 1, Integer::sum)));
    }

    /** A blast of another strike was kept off a TNT of strike {@code strikeId} (EntityExplosionImmunityMixin). */
    public static void shielded(int strikeId) {
        if (AUDITS.isEmpty()) return;
        Audited a = AUDITS.get(strikeId);
        if (a != null) a.audit.shielded();
    }

    private static void tickAudits() {
        for (Iterator<Audited> it = AUDITS.values().iterator(); it.hasNext(); ) {
            Audited a = it.next();
            for (int i = 0; i < a.tnt.length; i++) {
                TntEntity t = a.tnt[i];
                if (t == null) continue;
                if (t.isRemoved()) {
                    a.tnt[i] = null;
                    a.live--;
                } else {
                    a.audit.seen(i, a.fuse[i] - t.getFuse(), t.getX(), t.getY(), t.getZ());
                }
            }
            if (a.live > 0) continue;
            it.remove();
            StrikeAudit ref = AUDIT_REFS.get(a.audit.label());
            com.toprakeker.unstableweapons.UnstableWeapons.LOG.info(a.audit.line(a.target.getX(), a.target.getY(),
                    a.target.getZ(), a.shot, ref));
            if (ref == null && !a.audit.overlapped()) AUDIT_REFS.put(a.audit.label(), a.audit);
        }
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
                    if (k.audit != null) {
                        Vec3d v = k.tnt.getVelocity();
                        k.audit.kicked(k.index, v.x, v.y, v.z);
                    }
                    it.remove();
                }
            }
        }
        if (!AUDITS.isEmpty()) tickAudits();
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
        AUDITS.clear();
        AUDIT_REFS.clear();
        AUDIT_SHOTS.clear();
        STABS.clear();
        burstActive = false;
    }
}
