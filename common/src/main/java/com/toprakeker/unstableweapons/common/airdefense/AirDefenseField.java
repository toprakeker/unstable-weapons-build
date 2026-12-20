package com.toprakeker.unstableweapons.common.airdefense;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * One Air Defense fountain, platform independent. Every tick while it launches it throws {@code rate / 20} TNT
 * (fractions carry over) out of the launch point; each TNT is aimed at its own spot of the cloud and blown up there
 * when its flight time is over. The blast itself (damage by the hurt rule, no block damage) is the platform's
 * {@link Host#blast}. All running fountains together keep at most {@code maxAlive} TNT in flight; TNT over the cap
 * is not launched and counted as skipped.
 *
 * <p>The blast point is the planned one (vanilla TNT physics from the launch velocity), not the TNT entity's
 * position: Paper ticks at most {@code max-tnt-per-tick} TNT per tick, so its entities can lag behind, while the
 * cloud must stay where it was aimed. On Fabric the TNT does not collide (no-clip) and is exactly there anyway.
 *
 * <p>Pop limiter (0.3.1): a totem popped by an Air Defense blast starts the entity's {@code popInterval}; until it
 * is over no fountain damages that entity ({@link #spares}; knockback still applies). {@code maxPopsPerTarget} caps
 * the pops of one fountain per entity. The clock is the fountains' own tick count; it is reset when the last
 * fountain is done, so a later fountain never inherits an old interval.
 */
public final class AirDefenseField {

    /** What a fountain needs from the platform. */
    public interface Host {
        /** Spawns a primed TNT (tag {@link AirDefenseSettings#TNT_TAG}) with this velocity and fuse; handle or null. */
        Object spawnTnt(double x, double y, double z, double vx, double vy, double vz, int fuse);

        /** The TNT entity was removed by something else (killed, chunk unloaded). */
        boolean gone(Object tnt);

        void discard(Object tnt);

        /** Direct mode: spark streak out of the launch point along v. */
        void spark(double x, double y, double z, double vx, double vy, double vz);

        /** Launch point smoke and flame (every 4 ticks), primed sound (every 10). */
        void launchFx(double x, double y, double z, boolean smoke, boolean sound);

        /** One blast: particles, optional sound, damage + knockback by the rule. Report hits with {@link #hit}. */
        void blast(AirDefenseField field, double x, double y, double z, boolean sound);

        /** The fountain is over. */
        void done(AirDefenseField field, String summary);
    }

    private record Shell(Object tnt, double x, double y, double z) {
    }

    private static final List<AirDefenseField> RUNNING = new ArrayList<>();
    private static AirDefenseField blasting;
    private static int ids;
    /** Ticks while any fountain runs, and the tick of the last Air Defense totem pop per entity (uuid). */
    private static long clock;
    private static final Map<String, Long> LAST_POP = new HashMap<>();

    private final int id;
    private final Host host;
    private final AirDefenseSettings.Params p;
    private final double lx, ly, lz;
    private final Random rng;
    @SuppressWarnings("unchecked")
    private final List<Shell>[] slots = new List[AirDefenseSettings.MAX_FUSE + 2];
    private int age;
    private int alive;
    private double acc;
    private int launched, exploded, lost, skipped, hits, pops, peakAlive;
    private final Map<String, int[]> perEntity = new LinkedHashMap<>();
    private final Map<String, Integer> popsOf = new HashMap<>();
    private int spared;
    private double msSum, msMax, ownNs;
    private int msTicks;

    private AirDefenseField(Host host, AirDefenseSettings.Params p, double lx, double ly, double lz, Random rng) {
        this.id = ++ids;
        this.host = host;
        this.p = p;
        this.lx = lx;
        this.ly = ly;
        this.lz = lz;
        this.rng = rng;
    }

    /**
     * Starts a fountain whose launch point is {@code launchHeight} above (x, topY, z) (topY = top face of the target
     * block). Ticked by {@link #tickAll}.
     */
    public static AirDefenseField start(Host host, AirDefenseSettings.Params p, double x, double topY, double z, Random rng) {
        AirDefenseField f = new AirDefenseField(host, p, x, topY + p.launchHeight(), z, rng);
        RUNNING.add(f);
        return f;
    }

    /** For unit tests and the platform: start without registering. */
    static AirDefenseField detached(Host host, AirDefenseSettings.Params p, double x, double topY, double z, Random rng) {
        return new AirDefenseField(host, p, x, topY + p.launchHeight(), z, rng);
    }

    public int id() {
        return id;
    }

    public AirDefenseSettings.Params params() {
        return p;
    }

    public double launchX() {
        return lx;
    }

    public double launchY() {
        return ly;
    }

    public double launchZ() {
        return lz;
    }

    public int launched() {
        return launched;
    }

    public int exploded() {
        return exploded;
    }

    public int skipped() {
        return skipped;
    }

    public int hits() {
        return hits;
    }

    public int pops() {
        return pops;
    }

    public int alive() {
        return alive;
    }

    public int peakAlive() {
        return peakAlive;
    }

    public boolean launching() {
        return age < p.durationTicks();
    }

    public boolean done() {
        return !launching() && alive == 0;
    }

    /** Running fountains. */
    public static List<AirDefenseField> running() {
        return RUNNING;
    }

    /** TNT in flight of every running fountain. */
    public static int aliveAll() {
        int n = 0;
        for (AirDefenseField f : RUNNING) n += f.alive;
        return n;
    }

    /**
     * Ticks every fountain (once per server tick). {@code serverTickMs} = the server tick time so far, recorded for
     * the summary's mspt.
     */
    public static void tickAll(double serverTickMs) {
        if (RUNNING.isEmpty()) return;
        clock++;
        int alive = aliveAll();
        for (Iterator<AirDefenseField> it = RUNNING.iterator(); it.hasNext(); ) {
            AirDefenseField f = it.next();
            if (f.age > 0) {
                f.msSum += serverTickMs;
                f.msMax = Math.max(f.msMax, serverTickMs);
                f.msTicks++;
            }
            int before = f.alive;
            long t0 = System.nanoTime();
            try {
                f.tick(f.p.maxAlive() - alive);
            } catch (RuntimeException e) {
                f.discardAll();
                it.remove();
                throw e;
            } finally {
                f.ownNs += System.nanoTime() - t0;
            }
            alive += f.alive - before;
            if (f.done()) {
                it.remove();
                f.host.done(f, f.summary());
            }
        }
        if (RUNNING.isEmpty()) LAST_POP.clear();
    }

    /** Stops every fountain: TNT in flight is removed, no blasts, no summary. */
    public static int stopAll() {
        int n = RUNNING.size();
        for (AirDefenseField f : RUNNING) f.discardAll();
        RUNNING.clear();
        LAST_POP.clear();
        return n;
    }

    private void discardAll() {
        for (List<Shell> l : slots) {
            if (l == null) continue;
            for (Shell s : l) if (s.tnt != null) host.discard(s.tnt);
            l.clear();
        }
        alive = 0;
    }

    /** One tick: launch (at most {@code budget} TNT), then the blasts that are due. */
    void tick(int budget) {
        if (launching()) {
            acc += p.rate() / 20.0;
            while (acc >= 1) {
                acc -= 1;
                if (budget <= 0) {
                    skipped++;
                    continue;
                }
                launch();
                budget--;
            }
            host.launchFx(lx, ly, lz, age % 4 == 0, age % 10 == 0);
        }
        peakAlive = Math.max(peakAlive, alive);
        List<Shell> due = slots[age % slots.length];
        if (due != null && !due.isEmpty()) {
            for (Shell s : due) {
                alive--;
                if (s.tnt != null) {
                    if (host.gone(s.tnt)) {
                        lost++;
                        continue;
                    }
                    host.discard(s.tnt);
                }
                blast(s.x, s.y, s.z);
            }
            due.clear();
        }
        age++;
    }

    private void launch() {
        AirDefenseMath.Shot s = AirDefenseMath.pick(p, rng);
        launched++;
        Object tnt = null;
        if (p.direct()) host.spark(lx, ly, lz, s.vx(), s.vy(), s.vz());
        else {
            tnt = host.spawnTnt(lx, ly, lz, s.vx(), s.vy(), s.vz(), s.ticks() + 3); // we blow it up at tick n
            if (tnt == null) {
                lost++;
                return;
            }
        }
        int slot = (age + s.ticks()) % slots.length;
        if (slots[slot] == null) slots[slot] = new ArrayList<>();
        slots[slot].add(new Shell(tnt, lx + s.dx(), ly + s.dy(), lz + s.dz()));
        alive++;
    }

    private void blast(double x, double y, double z) {
        exploded++;
        boolean sound = p.soundEvery() > 0 && exploded % p.soundEvery() == 0;
        blasting = this;
        try {
            host.blast(this, x, y, z, sound);
        } finally {
            blasting = null;
        }
    }

    /** Platform: an entity was damaged by a blast of this fountain. */
    public void hit(String name) {
        hits++;
        if (perEntity.size() < 32 || perEntity.containsKey(name)) perEntity.computeIfAbsent(name, k -> new int[2])[0]++;
    }

    /** Platform totem hook without an id (no pop limit for it). */
    public static void onTotemPop(String name) {
        onTotemPop(null, name);
    }

    /**
     * Platform totem hook: a totem popped; counted for the fountain whose blast is running, and it starts the
     * entity's pop interval.
     */
    public static void onTotemPop(String uuid, String name) {
        AirDefenseField f = blasting;
        if (f == null) return;
        f.pops++;
        if (f.perEntity.size() < 32 || f.perEntity.containsKey(name)) f.perEntity.computeIfAbsent(name, k -> new int[2])[1]++;
        if (uuid != null) {
            LAST_POP.put(uuid, clock);
            f.popsOf.merge(uuid, 1, Integer::sum);
        }
    }

    /**
     * Must this fountain leave the entity unharmed now? True inside its pop interval (a totem popped by any
     * fountain less than {@code popInterval} ago) or once this fountain popped {@code maxPopsPerTarget} totems on it.
     * Counted as spared.
     */
    public boolean spares(String uuid) {
        if (uuid == null) return false;
        boolean s = false;
        if (p.popIntervalTicks() > 0) {
            Long t = LAST_POP.get(uuid);
            s = t != null && clock - t < p.popIntervalTicks();
        }
        if (!s && p.maxPops() > 0) s = popsOf.getOrDefault(uuid, 0) >= p.maxPops();
        if (s) spared++;
        return s;
    }

    /** Totems this fountain popped on one entity. */
    public int popsOf(String uuid) {
        return popsOf.getOrDefault(uuid, 0);
    }

    /** Blast-entity pairs left unharmed by the pop limiter. */
    public int spared() {
        return spared;
    }

    /** The fountains' tick clock (tests). */
    static long clock() {
        return clock;
    }

    /** The fountain whose blast is running (null outside blasts). */
    public static AirDefenseField blasting() {
        return blasting;
    }

    public String summary() {
        StringBuilder who = new StringBuilder();
        int shown = 0;
        for (Map.Entry<String, int[]> e : perEntity.entrySet()) {
            if (shown++ == 8) {
                who.append(", ...");
                break;
            }
            who.append(who.isEmpty() ? "" : ", ").append(e.getKey()).append(' ').append(e.getValue()[0]).append("h/")
                    .append(e.getValue()[1]).append('p');
        }
        double avg = msTicks == 0 ? 0 : msSum / msTicks;
        return String.format(Locale.ROOT,
                "#%d %s/%s: %d TNT, %d blasts, %.0f/s for %.1f s, radius %.0f, height %.0f-%.0f, peak %d in flight, %d skipped (maxAlive %d), %d lost"
                        + " | hits %d, totem pops %d%s, spared %d | own %.2f ms/tick, server mspt avg %.2f max %.2f",
                id, p.direct() ? "direct" : "tnt", p.grid() ? "grid" : "free", launched, exploded, p.rate(),
                p.durationTicks() / 20.0, p.radius(), p.minAlt(), p.maxAlt(), peakAlive, skipped, p.maxAlive(), lost,
                hits, pops, who.isEmpty() ? "" : " [" + who + "]", spared, ownNs / 1e6 / Math.max(1, age), avg, msMax);
    }
}
