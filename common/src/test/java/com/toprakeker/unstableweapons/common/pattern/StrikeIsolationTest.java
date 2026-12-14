package com.toprakeker.unstableweapons.common.pattern;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

/**
 * Nuke strikes that overlap in space and time. A small simulation of vanilla primed TNT (gravity 0.04, drag 0.98,
 * ground friction, the kick at "age", the explosion push within 2 x power, full exposure) on a flat floor runs the
 * rings nuke the way the platforms do (kick per TNT at the end of the tick its fuse says, strike id per strike,
 * {@link StrikeIsolation#shields} asked for every TNT inside a blast). Every strike is recorded tick by tick and
 * compared with a strike that was alone.
 */
class StrikeIsolationTest {

    private static final int SIZE = 10;
    private static final double POWER = 4.0;
    /**
     * A strike at another absolute position computes with other rounding in x / z (its own blasts push its TNT, and
     * that push divides by small distances): a millionth of a block is "the same place".
     */
    private static final double NEARBY_EPS = 1e-6;

    /** One primed TNT of the simulation. */
    private static final class Tnt {
        double x, y, z, vx, vy, vz;
        int fuse;
        final int spawnFuse, strike, index;
        final TntSpawn spawn;
        boolean kicked, gone;

        Tnt(TntSpawn s, int strike, int index, double tx, double tz) {
            this.spawn = s;
            this.strike = strike;
            this.index = index;
            this.x = tx + 0.5 + s.dx();
            this.y = s.dy();
            this.z = tz + 0.5 + s.dz();
            this.vx = s.vx();
            this.vy = s.vy();
            this.vz = s.vz();
            this.fuse = this.spawnFuse = s.fuse();
        }
    }

    /** A strike of the simulation: its TNT, its audit and its full trace (x, y, z, vx, vy, vz per TNT per tick). */
    private static final class Strike {
        final int id;
        final double tx, tz;
        final List<Tnt> tnt = new ArrayList<>();
        final StrikeAudit audit;
        final List<double[]> trace = new ArrayList<>();

        Strike(int id, double tx, double tz, List<TntSpawn> spawns) {
            this.id = id;
            this.tx = tx;
            this.tz = tz;
            this.audit = new StrikeAudit(id, "rings size " + SIZE, tx + 0.5, tz + 0.5, spawns);
            for (int i = 0; i < spawns.size(); i++) tnt.add(new Tnt(spawns.get(i), id, i, tx, tz));
        }
    }

    /** The world: TNT tick in spawn order, as entities do. */
    private static final class Sim {
        final boolean isolate;
        final List<Tnt> all = new ArrayList<>();
        final List<Strike> strikes = new ArrayList<>();
        final List<int[]> plan = new ArrayList<>(); // tick, tx, tz
        int tick;
        int shielded, pushed;

        Sim(boolean isolate) {
            this.isolate = isolate;
        }

        Sim fire(int atTick, int tx, int tz) {
            plan.add(new int[] {atTick, tx, tz});
            return this;
        }

        List<Strike> run() {
            int id = 1;
            while (true) {
                for (int[] p : plan) {
                    if (p[0] != tick) continue;
                    List<TntSpawn> spawns = Patterns.NUKES.get("rings").spawns(new NukeParams(SIZE, 72, 80), new SplittableRandom(tick));
                    Strike s = new Strike(isolate ? id : 0, p[1], p[2], spawns);
                    id++;
                    strikes.add(s);
                    all.addAll(s.tnt);
                }
                for (Tnt t : all) if (!t.gone) move(t);
                // end of tick: kicks (PatternRuntime.tick), then the audit sample
                for (Strike s : strikes) {
                    double[] row = new double[6 * s.tnt.size()];
                    boolean alive = false;
                    for (Tnt t : s.tnt) {
                        alive |= !t.gone;
                        if (t.gone) {
                            java.util.Arrays.fill(row, 6 * t.index, 6 * t.index + 6, Double.NaN);
                            continue;
                        }
                        if (!t.kicked && t.spawn.hasKick() && t.fuse <= t.spawnFuse - (t.spawn.kickAge() - 1)) {
                            t.vx = t.spawn.kvx();
                            t.vy = t.spawn.kvy();
                            t.vz = t.spawn.kvz();
                            t.kicked = true;
                            s.audit.kicked(t.index, t.vx, t.vy, t.vz);
                        }
                        s.audit.seen(t.index, t.spawnFuse - t.fuse, t.x, t.y, t.z);
                        row[6 * t.index] = t.x - (s.tx + 0.5);
                        row[6 * t.index + 1] = t.y;
                        row[6 * t.index + 2] = t.z - (s.tz + 0.5);
                        row[6 * t.index + 3] = t.vx;
                        row[6 * t.index + 4] = t.vy;
                        row[6 * t.index + 5] = t.vz;
                    }
                    if (alive) s.trace.add(row);
                }
                tick++;
                boolean left = false;
                for (Tnt t : all) left |= !t.gone;
                boolean pending = false;
                for (int[] p : plan) pending |= p[0] >= tick;
                if (!left && !pending) return strikes;
                assertTrue(tick < 2000, "simulation does not end");
            }
        }

        private void move(Tnt t) {
            t.vy -= 0.04;
            t.x += t.vx;
            t.z += t.vz;
            boolean ground = false;
            if (t.y + t.vy <= 0) {
                t.y = 0;
                t.vy = 0;
                ground = true;
            } else {
                t.y += t.vy;
            }
            t.vx *= 0.98;
            t.vy *= 0.98;
            t.vz *= 0.98;
            if (ground) {
                t.vx *= 0.7;
                t.vy *= -0.5;
                t.vz *= 0.7;
            }
            if (--t.fuse <= 0) {
                t.gone = true;
                explode(t);
            }
        }

        private void explode(Tnt src) {
            double ex = src.x, ey = src.y + 0.98 * 0.0625, ez = src.z, reach = 2 * POWER;
            for (Tnt t : all) {
                if (t.gone) continue;
                double dx = t.x - ex, dy = t.y - ey, dz = t.z - ez; // TNT: eye height 0.15, push is aimed at the feet + eye
                double dist = Math.sqrt(dx * dx + dy * dy + dz * dz) / reach;
                if (dist > 1) continue;
                dy = t.y + 0.15 - ey;
                double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (len == 0) continue;
                if (StrikeIsolation.shields(t.strike, src.strike)) {
                    shielded++;
                    continue;
                }
                if (t.strike != src.strike || t.strike == 0) pushed++;
                double k = 1 - dist;
                t.vx += dx / len * k;
                t.vy += dy / len * k;
                t.vz += dz / len * k;
            }
        }
    }

    private static Strike alone() {
        return new Sim(true).fire(0, 0, 0).run().get(0);
    }

    private static void assertSameTrace(Strike ref, Strike s, double eps, String what) {
        assertEquals(ref.trace.size(), s.trace.size(), what + ": lifetime in ticks");
        for (int t = 0; t < ref.trace.size(); t++) {
            if (eps == 0) {
                assertArrayEquals(ref.trace.get(t), s.trace.get(t), what + ": positions / velocities at tick " + t);
            } else {
                assertArrayEquals(ref.trace.get(t), s.trace.get(t), eps, what + ": positions / velocities at tick " + t);
            }
        }
    }

    @Test
    void aStrikeAloneIsTheMeasuredRingsNuke() {
        Strike ref = alone();
        assertEquals(RingsNuke.total(SIZE), ref.tnt.size());
        StrikeAudit.Result r = ref.audit.compare(null);
        assertEquals(0, r.kick(), 0, "every TNT got exactly its pattern kick");
        // each ring is still a perfect circle right before the strike's first explosion
        int i = 0;
        double prev = 0;
        for (int k = 1; k <= SIZE; k++) {
            double radius = -1;
            for (int j = 0; j < RingsNuke.ringCount(k); j++, i++) {
                double[] p = ref.audit.preOf(i);
                double rad = Math.hypot(p[0], p[1]);
                if (radius < 0) radius = rad;
                assertEquals(radius, rad, 1e-9, "ring " + k + " tnt " + j);
                assertEquals(2 * Math.PI * j / RingsNuke.ringCount(k), (Math.atan2(p[1], p[0]) + 2 * Math.PI) % (2 * Math.PI), 1e-9);
            }
            assertTrue(radius > prev + 2.5, "ring " + k + " lands ~3 blocks outside ring " + (k - 1) + ": " + radius);
            prev = radius;
        }
    }

    @Test
    void twoStrikesAtTheSameSpotEachEqualTheSingleStrikeExactly() {
        Strike ref = alone();
        for (int gap : new int[] {1, 8, 30, 60}) { // 8 = a held use button, 30 = 1.5 s, 60 = 3 s
            Sim sim = new Sim(true).fire(0, 0, 0).fire(gap, 0, 0);
            List<Strike> s = sim.run();
            assertSameTrace(ref, s.get(0), 0, "first strike, second " + gap + " ticks later");
            assertSameTrace(ref, s.get(1), 0, "second strike, " + gap + " ticks after the first");
            for (Strike x : s) {
                StrikeAudit.Result r = x.audit.compare(ref.audit);
                assertEquals(0, r.kick(), 0);
                assertEquals(0, r.pre(), 0);
                assertEquals(0, r.fin(), 0);
            }
            if (gap <= 30) assertTrue(sim.shielded > 0, "gap " + gap + ": blasts of the other strike reached TNT and were kept off");
            assertEquals(0, sim.pushed, "no TNT was pushed by another strike");
        }
    }

    @Test
    void threeStrikesFromAHeldRodButtonEachEqualTheSingleStrike() {
        // the live incident: one rod, button held, a strike every 8 ticks at the same block
        Strike ref = alone();
        Sim sim = new Sim(true).fire(0, 0, 0).fire(8, 0, 0).fire(16, 0, 0);
        List<Strike> s = sim.run();
        for (int i = 0; i < 3; i++) {
            assertSameTrace(ref, s.get(i), 0, "strike " + (i + 1) + " of 3");
            assertEquals(0, s.get(i).audit.compare(ref.audit).fin(), 0);
        }
        assertTrue(sim.shielded > 10_000, "the strikes lie in each other's blasts: " + sim.shielded);
        // at the block of the incident: the same shape up to the rounding of the larger coordinates
        s = new Sim(true).fire(0, 89, 13).fire(8, 89, 13).fire(16, 89, 13).run();
        for (int i = 0; i < 3; i++) assertSameTrace(ref, s.get(i), NEARBY_EPS, "strike " + (i + 1) + " of 3 at 89 13");
    }

    @Test
    void twoStrikesAtNearbyTargetsEachEqualTheSingleStrike() {
        Strike ref = alone();
        int[][] offsets = {{10, 0}, {4, 1}, {-2, -1}, {0, 25}};
        for (int[] o : offsets) {
            for (int gap : new int[] {8, 30}) {
                Sim sim = new Sim(true).fire(0, 0, 0).fire(gap, o[0], o[1]);
                List<Strike> s = sim.run();
                String what = "offset " + o[0] + "," + o[1] + " gap " + gap;
                assertSameTrace(ref, s.get(0), 0, what + ", first strike");
                // the same numbers at another absolute position: equal up to floating point rounding of x / z
                assertSameTrace(ref, s.get(1), NEARBY_EPS, what + ", second strike");
                assertEquals(0, s.get(1).audit.compare(ref.audit).fin(), NEARBY_EPS);
                assertEquals(0, s.get(1).audit.compare(ref.audit).kick(), 0);
                assertTrue(sim.shielded > 0, what);
            }
        }
    }

    @Test
    void withoutIsolationTheSecondStrikeIsThrownAround() {
        // the reported bug: what vanilla explosion knockback does to an overlapping strike
        Strike ref = alone();
        for (int gap : new int[] {8, 30}) {
            Sim sim = new Sim(false).fire(0, 0, 0).fire(gap, 0, 0);
            List<Strike> s = sim.run();
            assertTrue(sim.pushed > 0);
            StrikeAudit.Result second = s.get(1).audit.compare(ref.audit);
            assertEquals(0, second.kick(), 0, "the kicks themselves were always per TNT");
            System.out.println("no isolation, gap " + gap + " ticks: " + sim.pushed + " pushes, second strike off by up to "
                    + second.fin() + " blocks");
            assertTrue(second.fin() > (gap == 8 ? 3 : 0.2),
                    "gap " + gap + ": TNT of the second strike end up blocks away: " + second.fin());
        }
    }

    @Test
    void idsAndTags() {
        int a = StrikeIsolation.nextId(), b = StrikeIsolation.nextId();
        assertNotEquals(0, a);
        assertNotEquals(a, b);
        assertEquals(a, StrikeIsolation.idOf(List.of("toa_nuke", "uw_power=6.0", StrikeIsolation.tag(a))));
        assertEquals(0, StrikeIsolation.idOf(List.of("toa_nuke")));
        assertEquals(0, StrikeIsolation.idOf(List.of("uw_strike=abc")));
        assertTrue(StrikeIsolation.shields(a, b));
        assertFalse(StrikeIsolation.shields(a, a), "a strike's own blasts push its TNT as in vanilla");
        assertFalse(StrikeIsolation.shields(0, b), "plain TNT (no strike) is pushed as in vanilla");
        assertFalse(StrikeIsolation.shields(a, 0), "plain TNT pushes strike TNT as in vanilla");
    }

    @Test
    void settingsExist() {
        var osc = com.toprakeker.unstableweapons.common.config.ArsenalSchemas.SYSTEMS
                .get(com.toprakeker.unstableweapons.common.config.ArsenalSchemas.OSC);
        assertNotNull(osc.get(StrikeIsolation.ISOLATE));
        assertNotNull(osc.get(StrikeIsolation.AUDIT));
        var s = osc.create();
        assertTrue(s.getBool(StrikeIsolation.ISOLATE), "on by default");
        assertFalse(s.getBool(StrikeIsolation.AUDIT));
    }

    @Test
    void auditLine() {
        Strike ref = alone();
        String line = ref.audit.line(300, 56, 0, 1, null);
        assertTrue(line.matches("strike audit id=1 nuke rings size 10 at 300 56 0 shot=1: tnt=1150 overlapped=false "
                + "shielded=0 ref=none kick=0\\.000000 pre=- final=-"), line);
        List<Strike> s = new Sim(true).fire(0, 0, 0).fire(30, 0, 0).run();
        s.get(1).audit.markOverlapped();
        String second = s.get(1).audit.line(300, 56, 250, 2, ref.audit);
        assertTrue(second.matches("strike audit id=2 nuke rings size 10 at 300 56 250 shot=2: tnt=1150 overlapped=true "
                + "shielded=0 ref=1 kick=0\\.000000 pre=0\\.000 final=0\\.000"), second);
    }
}
