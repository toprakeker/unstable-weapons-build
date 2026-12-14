package com.toprakeker.unstableweapons.common.pattern;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Column layouts of every stab type against the measured Orbital+ numbers (reference/observed/spec.md 4.2). */
class StabTypesTest {

    /** Orbital+ timing (one column every 2 ticks), which the layout tests compare against. */
    private static final StabParams ORBITAL_PLUS_RATE = new StabParams(4, 4, 0, LayoutStab.COLUMN_GAP, 1);

    private static List<StabColumn> cols(String type) {
        return Patterns.STABS.get(type).columns(ORBITAL_PLUS_RATE);
    }

    private static double r(StabColumn c) {
        return Math.hypot(c.dx(), c.dz());
    }

    private static double deg(StabColumn c) {
        double a = Math.toDegrees(Math.atan2(c.dz(), c.dx()));
        return a < 0 ? a + 360 : a;
    }

    @Test
    void allTypesAreRegistered() {
        assertEquals(List.of("default", "square", "circle", "wide_circle", "star", "spiral"), Patterns.STABS.ids());
    }

    @Test
    void defaultRateStartsColumnsOneAfterAnother() {
        StabParams p = StabParams.defaults(0);
        assertEquals(2, p.columnInterval());
        assertEquals(1, p.columnsPerTick());
        for (String id : Patterns.STABS.ids()) {
            List<StabColumn> c = Patterns.STABS.get(id).columns(p);
            for (int i = 0; i < c.size(); i++) assertEquals(2 * i, c.get(i).delayTicks(), id + " column " + i);
        }
        assertEquals(520, Patterns.STABS.get("spiral").columns(p).get(260).delayTicks(), "261 columns: 26 s at least");
        List<StabColumn> all = Patterns.STABS.get("circle").columns(new StabParams(4, 2, 0, 0, 1));
        assertTrue(all.stream().allMatch(c -> c.delayTicks() == 0), "interval 0 = all columns at once");
        List<StabColumn> fast = Patterns.STABS.get("square").columns(new StabParams(4, 2, 0, 5, 3));
        assertEquals(List.of(0, 0, 0, 5, 5, 5, 10), fast.stream().limit(7).map(StabColumn::delayTicks).toList());
    }

    @Test
    void shapedColumnsUseTheShapeTntPerLevelTheSingleStabKeepsItsOwn() {
        for (StabParams p : List.of(StabParams.defaults(0), new StabParams(7, 3, 12, 2, 1),
                new StabParams(1, 1, 0, 3, 2))) {
            assertEquals(List.of(new StabColumn(0, 0, p.perBlock(), 0)), Patterns.STABS.get("default").columns(p));
            for (String id : Patterns.STABS.ids()) {
                if (id.equals("default")) continue;
                for (StabColumn c : Patterns.STABS.get(id).columns(p)) {
                    assertEquals(p.shapePerBlock(), c.perBlock(), id + ": stab.shapeTntPerBlock TNT per level");
                }
            }
        }
        var osc = com.toprakeker.unstableweapons.common.config.ArsenalSchemas.SYSTEMS.get("osc").create();
        assertEquals(0, osc.getInt("stab.depth"), "default depth: the whole column, down to bedrock");
        assertEquals(4, osc.getInt("stab.tntPerBlock"), "the single stab is unchanged");
        assertEquals(2, osc.getInt(OscPatternSettings.STAB_SHAPE_TNT_PER_BLOCK), "shaped columns: half of it");
        assertEquals(4.0, osc.getDouble(OscPatternSettings.POWER));
        assertEquals(StabParams.DEFAULT_COLUMN_INTERVAL, osc.getInt(OscPatternSettings.STAB_COLUMN_INTERVAL));
        assertEquals(StabParams.DEFAULT_COLUMNS_PER_TICK, osc.getInt(OscPatternSettings.STAB_COLUMNS_PER_TICK));
        assertNull(osc.set(OscPatternSettings.STAB_SHAPE_TNT_PER_BLOCK, "4"), "configurable");
        assertEquals(4, osc.getInt(OscPatternSettings.STAB_SHAPE_TNT_PER_BLOCK));
        assertNotNull(osc.set(OscPatternSettings.STAB_SHAPE_TNT_PER_BLOCK, "0"), "at least 1");
    }

    @Test
    void everyMultiColumnTypeFiresOneColumnEveryTwoTicksAtOrbitalPlusRate() {
        for (String id : Patterns.STABS.ids()) {
            List<StabColumn> c = cols(id);
            for (int i = 0; i < c.size(); i++) {
                assertEquals(2 * i, c.get(i).delayTicks(), id + " column " + i);
                assertEquals(4, c.get(i).perBlock());
            }
            assertEquals(c, cols(id), "deterministic");
        }
    }

    @Test
    void square() {
        List<StabColumn> c = cols("square");
        assertEquals(25, c.size());
        int i = 0;
        for (int x = -10; x <= 10; x += 5) {
            for (int z = -10; z <= 10; z += 5) {
                assertEquals(x, c.get(i).dx());
                assertEquals(z, c.get(i).dz());
                i++;
            }
        }
        assertEquals(48, c.get(c.size() - 1).delayTicks(), "last column t0+12+48 = t0+60 in Orbital+");
    }

    @Test
    void circle() {
        List<StabColumn> c = cols("circle");
        assertEquals(136, c.size());
        assertEquals(0, r(c.get(0)));
        int[] counts = {7, 13, 19, 26, 32, 38};
        int i = 1;
        for (int k = 1; k <= 6; k++) {
            int n = counts[k - 1];
            assertEquals(n, CircleStab.ringColumns(4 * k, 4));
            for (int j = 0; j < n; j++, i++) {
                assertEquals(4 * k, r(c.get(i)), 1e-9);
                assertEquals(360.0 * j / n, j == 0 ? 0 : deg(c.get(i)), 1e-9);
            }
        }
        assertEquals(270, c.get(135).delayTicks(), "last column t0+282 in Orbital+ (12 + 270)");
    }

    @Test
    void wideCircleIsBiggerWithTheSameRule() {
        List<StabColumn> c = cols("wide_circle");
        assertEquals(231, c.size());
        int[] counts = {7, 13, 19, 26, 32, 38, 44, 51};
        int i = 1;
        for (int k = 1; k <= 8; k++) {
            assertEquals(counts[k - 1], CircleStab.ringColumns(6 * k, 6));
            for (int j = 0; j < counts[k - 1]; j++, i++) assertEquals(6 * k, r(c.get(i)), 1e-9);
        }
        double maxCircle = cols("circle").stream().mapToDouble(StabTypesTest::r).max().orElseThrow();
        double maxWide = c.stream().mapToDouble(StabTypesTest::r).max().orElseThrow();
        assertEquals(24, maxCircle, 1e-9);
        assertEquals(48, maxWide, 1e-9);
        // neighbouring columns on a ring ~6 blocks apart (circle ~4)
        for (int k = 1; k <= 8; k++) {
            double gap = 2 * Math.PI * 6 * k / counts[k - 1];
            assertTrue(gap > 5 && gap <= 6, "gap " + gap);
        }
    }

    @Test
    void star() {
        List<StabColumn> c = cols("star");
        assertEquals(251, c.size());
        assertEquals(0, r(c.get(0)));
        int[] perStar = {10, 20, 30, 40, 40, 50, 60};
        int i = 1;
        for (int k = 1; k <= 7; k++) {
            assertEquals(perStar[k - 1], 10 * StarStab.perEdge(k));
            double R = 30.0 * k / 7;
            StabColumn first = c.get(i);
            assertEquals(0, first.dx(), 1e-9, "star starts on +Z");
            assertEquals(R, first.dz(), 1e-9);
            for (int j = 0; j < perStar[k - 1]; j++, i++) {
                double rr = r(c.get(i));
                assertTrue(rr <= R + 1e-9 && rr >= 0.4 * R * Math.cos(Math.toRadians(36)) - 1e-9, "inside the star");
            }
            // the first column of edge 1 is the inner vertex at 126 deg
            StabColumn inner = c.get(i - perStar[k - 1] + StarStab.perEdge(k));
            assertEquals(0.4 * R, r(inner), 1e-9);
            assertEquals(126, deg(inner), 1e-9);
        }
        assertEquals(500, c.get(250).delayTicks(), "last column t0+512 in Orbital+");
        double edge = Math.hypot(StarStab.vertex(7, 1)[0] - StarStab.vertex(7, 0)[0],
                StarStab.vertex(7, 1)[1] - StarStab.vertex(7, 0)[1]);
        assertEquals(0.7161 * 30, edge, 0.01);
    }

    @Test
    void spiral() {
        List<StabColumn> c = cols("spiral");
        assertEquals(261, c.size());
        StabColumn first = c.get(0);
        assertEquals(16.87, r(first), 0.01);
        assertEquals(94.9, deg(first), 0.05);
        StabColumn end0 = c.get(86);
        assertEquals(0, end0.dx(), 1e-9);
        assertEquals(80, end0.dz(), 1e-9);
        assertEquals(210, deg(c.get(87 + 86)), 1e-9);
        assertEquals(330, deg(c.get(174 + 86)), 1e-9);
        for (int a = 0; a < 3; a++) {
            double prev = 0;
            for (int k = 0; k < 87; k++) {
                StabColumn col = c.get(a * 87 + k);
                assertTrue(r(col) > prev, "inner -> outer");
                prev = r(col);
                // arm a = arm 0 rotated by 120 deg * a
                StabColumn base = c.get(k);
                double rot = Math.toRadians(120 * a);
                assertEquals(base.dx() * Math.cos(rot) - base.dz() * Math.sin(rot), col.dx(), 1e-9);
                assertEquals(base.dx() * Math.sin(rot) + base.dz() * Math.cos(rot), col.dz(), 1e-9);
            }
        }
        // equal arc length steps along the spiral: r_k^2 grows linearly
        for (int k = 1; k < 86; k++) {
            double d1 = r(c.get(k)) * r(c.get(k)) - r(c.get(k - 1)) * r(c.get(k - 1));
            double d2 = r(c.get(k + 1)) * r(c.get(k + 1)) - r(c.get(k)) * r(c.get(k));
            assertEquals(d1, d2, 1e-6);
        }
        assertEquals(520, c.get(260).delayTicks(), "last column t0+532 in Orbital+");
    }

    @Test
    void wholeColumnsKeepTheirSpacingWhenTheScheduleSlips() {
        List<String> log = new ArrayList<>();
        StabQueue q = new StabQueue();
        for (int i = 0; i < 4; i++) q.add(2L * i, new FakeColumn("c" + i, 1, log), 0, true); // due 0, 2, 4, 6
        assertEquals(4, q.tick(0, 0, true));
        assertEquals(0, q.tick(1, 0, true));
        for (int t = 2; t < 7; t++) assertEquals(0, q.tick(t, 0, false), "time debt: c1 waits");
        assertEquals(5, q.slip());
        assertEquals(4, q.tick(7, 0, true), "c1 goes once the debt is paid");
        assertEquals(List.of("c0100", "c1100"), log);
        assertEquals(0, q.tick(8, 0, true), "c2 does not pile up: still 2 ticks after c1");
        assertEquals(4, q.tick(9, 0, true));
        assertEquals(0, q.tick(10, 0, true));
        assertEquals(4, q.tick(11, 0, true));
        assertFalse(q.busy());
        q.add(12, new FakeColumn("n", 1, log), 0, true);
        assertEquals(0, q.slip(), "a new strike on an idle queue starts on time");
        assertEquals(4, q.tick(12, 0, true));
    }

    @Test
    void defaultStabIsOneColumn() {
        assertEquals(List.of(new StabColumn(0, 0, 4, 0)), cols("default"));
    }

    // ------------------------------------------------------------- spawn budget

    private static final class FakeColumn implements StabQueue.Column {
        final String name;
        final int levels;
        final List<String> log;
        boolean walked;

        FakeColumn(String name, int levels, List<String> log) {
            this.name = name;
            this.levels = levels;
            this.log = log;
        }

        @Override
        public int[] levels() {
            walked = true;
            int[] out = new int[levels];
            for (int i = 0; i < levels; i++) out[i] = 100 - i;
            return out;
        }

        @Override
        public int spawn(int y) {
            log.add(name + y);
            return 4;
        }

        @Override
        public int perBlock() {
            return 4;
        }
    }

    @Test
    void queueSplitsColumnsToTheBudgetInOrder() {
        List<String> log = new ArrayList<>();
        StabQueue q = new StabQueue();
        FakeColumn a = new FakeColumn("a", 30, log), b = new FakeColumn("b", 30, log);
        q.add(0, a, 40, false);
        q.add(2, b, 40, false);
        assertEquals(40, q.tick(0), "10 levels x 4 TNT");
        assertFalse(b.walked);
        assertEquals(40, q.tick(1));
        assertEquals(40, q.tick(2), "a finishes (40), b is due but no budget left");
        assertFalse(b.walked, "b waits for a");
        assertEquals(40, q.tick(3));
        assertTrue(b.walked);
        assertEquals(40, q.tick(4));
        assertEquals(40, q.tick(5));
        assertEquals(0, q.tick(6));
        assertEquals(0, q.pending());
        assertEquals(60, log.size());
        assertEquals("a100", log.get(0));
        assertEquals("a71", log.get(29));
        assertEquals("b100", log.get(30), "top-down, columns in order");
    }

    @Test
    void queueNeverSplitsAnAtomicColumnAndAlwaysProgresses() {
        List<String> log = new ArrayList<>();
        StabQueue q = new StabQueue();
        q.add(0, new FakeColumn("big", 200, log), 40, true);
        assertEquals(800, q.tick(0), "a whole column alone in its tick, even above the cap");
        q.add(1, new FakeColumn("x", 5, log), 40, false);
        q.add(1, new FakeColumn("y", 100, log), 40, true);
        assertEquals(20, q.tick(1), "x fits, y would overflow: waits");
        assertEquals(400, q.tick(2), "y alone");
        assertEquals(0, q.pending());
        StabQueue unlimited = new StabQueue();
        unlimited.add(0, new FakeColumn("u", 500, log), 0, false);
        assertEquals(2000, unlimited.tick(0), "cap 0 = no cap");
    }

    @Test
    void queueRespectsDueTicks() {
        List<String> log = new ArrayList<>();
        StabQueue q = new StabQueue();
        q.add(5, new FakeColumn("a", 1, log), 100, false);
        assertEquals(0, q.tick(4));
        assertEquals(4, q.tick(5));
    }

    @Test
    void queueTakesTheSmallerOfCapAndAdaptiveBudget() {
        List<String> log = new ArrayList<>();
        StabQueue q = new StabQueue();
        q.add(0, new FakeColumn("a", 30, log), 100, false);
        assertEquals(16, q.tick(0, 16));
        assertEquals(100, q.tick(1, 0), "adaptive 0 = cap only");
        assertTrue(q.busy());
    }

    @Test
    void queueCountsOnlyTheTntReallySpawned() {
        List<String> log = new ArrayList<>();
        StabQueue q = new StabQueue();
        q.add(0, new StabQueue.Column() {
            public int[] levels() { return new int[] {5, 4, 3, 2, 1}; }
            public int spawn(int y) { log.add("y" + y); return y % 2 == 0 ? 0 : 4; } // even levels already dug out
            public int perBlock() { return 4; }
        }, 8, false);
        assertEquals(8, q.tick(0), "levels 5, 4 (gone), 3");
        assertEquals(List.of("y5", "y4", "y3"), log);
        assertEquals(4, q.tick(1));
        assertFalse(q.busy());
    }

    @Test
    void wholeColumnsStartTogetherUpToTheSafetyCapIgnoringTheTntBudget() {
        List<String> log = new ArrayList<>();
        StabQueue q = new StabQueue();
        for (int i = 0; i < 8; i++) q.add(0, new FakeColumn("c" + i, 121, log), 2000, true); // 484 TNT each
        assertEquals(4 * 484, q.tick(0, 16, true), "4 whole columns fit 2000, the adaptive 16 does not split them");
        assertEquals(4, q.pending());
        assertEquals(121 * 4, log.size(), "every level of each started column");
        assertEquals(4 * 484, q.tick(1, 16, true));
        assertFalse(q.busy());
        assertEquals(8, q.columnsDone());
        assertEquals(8 * 484, q.tntSpawned());
        StabQueue one = new StabQueue();
        one.add(0, new FakeColumn("big", 200, log), 100, true);
        assertEquals(800, one.tick(0, 8, true), "the first column of a tick always goes, whole");
    }

    @Test
    void wholeColumnsWaitWhileTheServerPaysBackSlowTicksButAlwaysProgress() {
        List<String> log = new ArrayList<>();
        StabQueue q = new StabQueue();
        q.add(0, new FakeColumn("a", 10, log), 0, true);
        q.add(0, new FakeColumn("b", 10, log), 0, true);
        assertEquals(0, q.tick(0, 0, false), "debt left: wait");
        assertEquals(80, q.tick(1, 0, true), "both, unlimited cap");
        q.add(2, new FakeColumn("late", 10, log), 0, true);
        for (int t = 2; t < 2 + StabQueue.MAX_ATOMIC_WAIT; t++) assertEquals(0, q.tick(t, 0, false));
        assertEquals(40, q.tick(2 + StabQueue.MAX_ATOMIC_WAIT, 0, false), "never waits longer than MAX_ATOMIC_WAIT");
        assertFalse(q.busy());
    }

    @Test
    void timeDebtFollowsSlowTicks() {
        StabBudget b = new StabBudget();
        assertTrue(b.atomicReady());
        b.update(3500, 1000, 4096);
        assertEquals(2500, b.debtMs(), 1e-9);
        assertFalse(b.atomicReady());
        b.update(5, 1000, 4096);
        b.update(5, 1000, 4096);
        assertFalse(b.atomicReady(), "510 ms left");
        b.update(5, 1000, 4096);
        assertTrue(b.atomicReady(), "paid back by 3 fast ticks");
        b.update(900, 1000, 4096);
        assertTrue(b.atomicReady(), "under the target: no debt");
        b.update(99_999, 0, 4096);
        assertTrue(b.atomicReady(), "target 0 = safety net off");
        b.update(5000, 1000, 0);
        b.reset();
        assertTrue(b.atomicReady());
    }

    @Test
    void budgetFollowsTheTickTime() {
        StabBudget b = new StabBudget();
        assertEquals(StabBudget.START, b.current());
        assertEquals(256, b.update(500, 0, 256), "target 0 = fixed cap");
        for (int i = 0; i < 40; i++) b.update(10, 40, 64); // fast ticks: grows up to the cap
        assertEquals(64, b.current());
        int c = b.update(100, 40, 256); // two and a half times slower than wanted -> shrink in proportion
        assertEquals((int) Math.floor(64 * 40 / 100.0), c);
        for (int i = 0; i < 20; i++) c = b.update(500, 40, 256);
        assertEquals(StabBudget.MIN, c, "never below MIN");
        int prev = c;
        c = b.update(10, 40, 256);
        assertTrue(c > prev, "fast ticks grow it");
        for (int i = 0; i < 200; i++) c = b.update(10, 40, 256);
        assertEquals(256, c, "never above the cap");
        assertEquals(4, new StabBudget().update(10, 40, 4), "a cap below MIN wins");
        int steady = b.update(35, 40, 256);
        assertEquals(256, steady, "between 80% and 100% of the target: unchanged");
    }
}
