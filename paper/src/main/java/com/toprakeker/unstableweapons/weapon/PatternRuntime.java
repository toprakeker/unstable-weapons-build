package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.pattern.OscPatternSettings;
import com.toprakeker.unstableweapons.common.pattern.StabBudget;
import com.toprakeker.unstableweapons.common.pattern.StabQueue;
import com.toprakeker.unstableweapons.common.pattern.StrikeAudit;
import com.toprakeker.unstableweapons.common.pattern.StrikeIsolation;
import com.toprakeker.unstableweapons.common.pattern.TntSpawn;
import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.util.Vector;

/**
 * Per-tick work of the nuke / stab patterns on Paper: TNT velocity kicks (counted by the TNT's fuse, so Spigot's
 * max-tnt-per-tick, which skips TNT ticks, does not bend the shape) and the stab column queue with its TNT-per-tick
 * budget; plus the OSC explosion damage multiplier, the isolation of overlapping nuke strikes (osc nuke
 * isolateStrikes) and the "strike audit" of nuke strikes (osc nuke audit). Starts its task / listener the first time it is used.
 */
public final class PatternRuntime implements Listener {

    private record Kick(TNTPrimed tnt, int kickAtFuse, Vector velocity, StrikeAudit audit, int index) {
    }

    /** A nuke strike followed for its "strike audit" line (osc nuke audit). */
    private static final class Audited {
        final StrikeAudit audit;
        final int x, y, z;
        final TNTPrimed[] tnt;
        final int[] fuse;
        final int shot;
        int live;

        Audited(StrikeAudit audit, int x, int y, int z, List<TntSpawn> spawns, TNTPrimed[] tnt, int shot) {
            this.audit = audit;
            this.x = x;
            this.y = y;
            this.z = z;
            this.tnt = tnt;
            this.fuse = new int[tnt.length];
            for (int i = 0; i < tnt.length; i++) fuse[i] = spawns.get(i).fuse();
            this.live = tnt.length;
            this.shot = shot;
        }
    }

    /** The velocity a TNT of another strike had right before a blast, put back right after it. */
    private record Held(TNTPrimed tnt, Vector velocity, int strike) {
    }

    private static final Map<Integer, Audited> AUDITS = new LinkedHashMap<>();
    /** The first undisturbed audited strike per pattern label: what later strikes are measured against. */
    private static final Map<String, StrikeAudit> AUDIT_REFS = new HashMap<>();
    private static final Map<String, Integer> AUDIT_SHOTS = new HashMap<>();
    /** Isolated strikes with TNT left (strike id -> TNT not exploded yet); blasts only look around when 2+ live. */
    private static final Map<Integer, Integer> LIVE_STRIKES = new HashMap<>();
    private static final List<Held> HELD = new ArrayList<>();

    private static final List<Kick> KICKS = new ArrayList<>();
    private static final StabQueue STABS = new StabQueue();
    private static final StabBudget BUDGET = new StabBudget();
    private static int cap = 256, targetMs = 45;
    private static double lastTickMs;
    // stats of the current stab strike (queue busy -> idle), logged when it is done
    private static boolean burstActive;
    private static long burstStartNs, burstTicks;
    private static double burstMaxMs, burstSumMs;
    private static boolean hooked;

    private PatternRuntime() {
    }

    public static synchronized void ensureStarted() {
        if (hooked) return;
        hooked = true;
        UnstableWeaponsPlugin plugin = UnstableWeaponsPlugin.get();
        Bukkit.getScheduler().runTaskTimer(plugin, PatternRuntime::tick, 1L, 1L);
        Bukkit.getPluginManager().registerEvents(new PatternRuntime(), plugin);
    }

    /** Overwrite the velocity right before the TNT's {@code age}-th move (see TntSpawn), counted by its fuse. */
    public static void kick(TNTPrimed tnt, int fuse, int age, Vector velocity) {
        kick(tnt, fuse, age, velocity, null, 0);
    }

    /** @param audit the strike's audit (or null) and the TNT's index in it: gets the velocity that was applied */
    public static void kick(TNTPrimed tnt, int fuse, int age, Vector velocity, StrikeAudit audit, int index) {
        ensureStarted();
        if (age <= 1) {
            tnt.setVelocity(velocity);
            if (audit != null) audit.kicked(index, velocity.getX(), velocity.getY(), velocity.getZ());
            return;
        }
        KICKS.add(new Kick(tnt, fuse - (age - 1), velocity, audit, index));
    }

    /** {@code count} TNT of the isolated strike {@code strikeId} (0 = not isolated) were spawned. */
    public static void strikeSpawned(int strikeId, int count) {
        if (strikeId == 0 || count <= 0) return;
        ensureStarted();
        LIVE_STRIKES.merge(strikeId, count, Integer::sum);
    }

    /** Follow a strike's TNT (all spawned this tick, same order as {@code spawns}) until they are gone. */
    public static void audit(StrikeAudit audit, int x, int y, int z, List<TntSpawn> spawns, TNTPrimed[] tnt) {
        ensureStarted();
        if (!AUDITS.isEmpty()) {
            audit.markOverlapped();
            for (Audited a : AUDITS.values()) a.audit.markOverlapped();
        }
        AUDITS.put(audit.id(), new Audited(audit, x, y, z, spawns, tnt,
                AUDIT_SHOTS.merge(x + " " + y + " " + z, 1, Integer::sum)));
    }

    private static void tickAudits() {
        for (Iterator<Audited> it = AUDITS.values().iterator(); it.hasNext(); ) {
            Audited a = it.next();
            for (int i = 0; i < a.tnt.length; i++) {
                TNTPrimed t = a.tnt[i];
                if (t == null) continue;
                if (!t.isValid()) {
                    a.tnt[i] = null;
                    a.live--;
                } else {
                    Location l = t.getLocation();
                    a.audit.seen(i, a.fuse[i] - t.getFuseTicks(), l.getX(), l.getY(), l.getZ());
                }
            }
            if (a.live > 0) continue;
            it.remove();
            StrikeAudit ref = AUDIT_REFS.get(a.audit.label());
            UnstableWeaponsPlugin.get().getLogger().info(a.audit.line(a.x, a.y, a.z, a.shot, ref));
            if (ref == null && !a.audit.overlapped()) AUDIT_REFS.put(a.audit.label(), a.audit);
        }
    }

    // ------------------------------------------------------------------ osc nuke isolateStrikes
    // Bukkit has no event for an explosion pushing a non-living entity, so the push is undone: right before a
    // strike TNT explodes (ExplosionPrimeEvent) the velocity of every TNT of OTHER strikes in reach is noted, and
    // right after the blast pushed the entities (EntityExplodeEvent comes after that step, in the same call) it is
    // put back. A TNT's position is not changed by a blast, only its velocity, so nothing else has to be undone.

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPrime(ExplosionPrimeEvent e) {
        restoreHeld(); // a blast whose EntityExplodeEvent never came (explosions that keep blocks)
        if (!(e.getEntity() instanceof TNTPrimed tnt)) return;
        int strike = StrikeIsolation.idOf(tnt.getScoreboardTags());
        if (strike == 0) return;
        LIVE_STRIKES.computeIfPresent(strike, (k, n) -> n > 1 ? n - 1 : null);
        // nothing of another strike left: no need to look around (a lone nuke costs nothing extra)
        if (LIVE_STRIKES.isEmpty() || LIVE_STRIKES.size() == 1 && LIVE_STRIKES.containsKey(strike)) return;
        double reach = 2.0 * e.getRadius() + 2.0; // vanilla pushes entities within 2 x power
        for (Entity other : tnt.getNearbyEntities(reach, reach, reach)) {
            if (!(other instanceof TNTPrimed o)) continue;
            int theirs = StrikeIsolation.idOf(o.getScoreboardTags());
            if (StrikeIsolation.shields(theirs, strike)) HELD.add(new Held(o, o.getVelocity(), theirs));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onExplode(EntityExplodeEvent e) {
        if (!HELD.isEmpty()) restoreHeld();
    }

    private static void restoreHeld() {
        if (HELD.isEmpty()) return;
        for (Held h : HELD) {
            if (!h.tnt.isValid()) continue;
            if (h.tnt.getVelocity().equals(h.velocity)) continue; // out of the blast's reach after all
            h.tnt.setVelocity(h.velocity);
            Audited a = AUDITS.get(h.strike);
            if (a != null) a.audit.shielded();
        }
        HELD.clear();
    }

    /** The stab queue; {@code maxPerTick} / {@code targetMs} (settings of the newest strike) bound its budget. */
    public static StabQueue stabQueue(int maxPerTick, int targetMspt) {
        ensureStarted();
        if (!STABS.busy()) {
            BUDGET.reset();
            STABS.resetStats();
            burstStartNs = System.nanoTime();
            burstActive = true;
            burstTicks = -1; // the first tick end seen is the one the strike fired in
            burstMaxMs = burstSumMs = 0;
        }
        cap = maxPerTick;
        targetMs = targetMspt;
        return STABS;
    }

    /** Runs at the start of every tick (= the state at the end of the previous one). */
    private static void tick() {
        if (!KICKS.isEmpty()) {
            for (Iterator<Kick> it = KICKS.iterator(); it.hasNext(); ) {
                Kick k = it.next();
                if (!k.tnt.isValid()) {
                    it.remove();
                } else if (k.tnt.getFuseTicks() <= k.kickAtFuse) {
                    k.tnt.setVelocity(k.velocity);
                    if (k.audit != null) {
                        Vector v = k.tnt.getVelocity();
                        k.audit.kicked(k.index, v.getX(), v.getY(), v.getZ());
                    }
                    it.remove();
                }
            }
        }
        restoreHeld();
        if (!AUDITS.isEmpty()) tickAudits();
        if (STABS.busy()) {
            STABS.tick(Bukkit.getCurrentTick(), BUDGET.update(lastTickMs, targetMs, cap), BUDGET.atomicReady());
        }
    }

    @EventHandler
    public void onTickEnd(ServerTickEndEvent e) {
        lastTickMs = e.getTickDuration();
        if (!burstActive) return;
        if (++burstTicks <= 0) return;
        burstSumMs += lastTickMs;
        burstMaxMs = Math.max(burstMaxMs, lastTickMs);
        if (!STABS.busy()) {
            // the last columns went off in this tick (or their TNT is still queued by max-tnt-per-tick)
            burstActive = false;
            double wall = (System.nanoTime() - burstStartNs) / 1e9;
            UnstableWeaponsPlugin.get().getLogger().info(String.format(java.util.Locale.ROOT,
                    "stab columns done: %d column(s), %d TNT, %d ticks in %.1f s (%.1f TPS), "
                            + "%.1f ms per tick on average, slowest tick %.0f ms",
                    STABS.columnsDone(), STABS.tntSpawned(), burstTicks, wall, burstTicks / Math.max(wall, 1e-3),
                    burstSumMs / Math.max(1, burstTicks), burstMaxMs));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof TNTPrimed tnt)) return;
        Set<String> tags = tnt.getScoreboardTags();
        if (tags.isEmpty()) return;
        float m = OscPatternSettings.tagValue(tags, OscPatternSettings.DAMAGE_TAG_PREFIX, 1f);
        if (m != 1f) e.setDamage(e.getDamage() * m);
    }
}
