package com.toprakeker.unstableweapons.common.pattern;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

/** Geometry of every nuke type against the measured Orbital+ numbers (reference/observed/spec.md section 3). */
class NukeTypesTest {

    private static List<TntSpawn> nuke(String type, int size, long seed) {
        return Patterns.NUKES.get(type).spawns(new NukeParams(size, 72, 80), new SplittableRandom(seed));
    }

    private static double angleDeg(double x, double z) {
        double a = Math.toDegrees(Math.atan2(z, x));
        return a < 0 ? a + 360 : a;
    }

    @Test
    void allTypesAreRegistered() {
        assertEquals(List.of("default", "rings", "mushroom", "supernova", "redstone", "compressed"), Patterns.NUKES.ids());
    }

    // ---------------------------------------------------------------- rings

    @Test
    void ringsTotalsMatchOrbitalPlus() {
        int[][] expect = {{1, 70}, {5, 450}, {10, 1150}, {20, 3300}, {31, 6820}};
        for (int[] e : expect) {
            assertEquals(e[1], RingsNuke.total(e[0]));
            assertEquals(e[1], nuke("rings", e[0], 1).size(), "size " + e[0]);
        }
    }

    @Test
    void ringsArePerfectlyEvenAndExact() {
        List<TntSpawn> s = nuke("rings", 31, 1);
        int idx = 0;
        for (int k = 1; k <= 31; k++) {
            int n = 60 + 10 * k;
            double h = 0.2 + 0.1 * k;
            for (int i = 0; i < n; i++) {
                TntSpawn t = s.get(idx++);
                assertEquals(0, t.dx());
                assertEquals(75, t.dy());
                assertEquals(0, t.dz());
                assertEquals(0, t.vx());
                assertEquals(0, t.vy());
                assertEquals(0, t.vz());
                assertEquals(94 + k, t.fuse());
                assertEquals(0, t.delayTicks());
                assertEquals(3, t.kickAge());
                assertEquals(0, t.kvy());
                assertEquals(h, Math.hypot(t.kvx(), t.kvz()), 1e-12, "ring speed");
                double expected = 360.0 * i / n;
                double got = angleDeg(t.kvx(), t.kvz());
                if (i == 0) {
                    assertEquals(h, t.kvx(), 0, "first TNT of every ring exactly east");
                    assertEquals(0, t.kvz(), 0);
                } else {
                    assertEquals(expected, got, 1e-9, "ring " + k + " tnt " + i);
                }
            }
        }
        assertEquals(s.size(), idx);
    }

    @Test
    void ringsAreBitForBitDeterministic() {
        List<TntSpawn> a = nuke("rings", 20, 1);
        List<TntSpawn> b = nuke("rings", 20, 987654321L);
        assertEquals(a, b, "the rng is never used");
        assertEquals(bits(a), bits(b));
        assertEquals(bits(a), bits(nuke("rings", 20, 1)));
    }

    @Test
    void ringSpacingIsConstant() {
        // constant speed step between rings -> constant landing spacing; even angular gaps inside a ring
        for (int k = 1; k < 31; k++) {
            assertEquals(0.1, RingsNuke.ringSpeed(k + 1) - RingsNuke.ringSpeed(k), 1e-12);
            assertEquals(10, RingsNuke.ringCount(k + 1) - RingsNuke.ringCount(k));
        }
    }

    // ------------------------------------------------------------- mushroom

    @Test
    void mushroomTotalsAndGroups() {
        int[][] expect = {{1, 150}, {5, 1068}, {10, 2421}, {20, 5745}};
        for (int[] e : expect) {
            assertEquals(e[1], MushroomNuke.total(e[0]));
            assertEquals(e[1], nuke("mushroom", e[0], 2).size(), "size " + e[0]);
        }
        List<TntSpawn> s = nuke("mushroom", 10, 3);
        // stem: 5 rings, h 0.125..0.525, vy -0.4..-1.8, launched at spawn
        Map<String, Integer> groups = groups(s);
        assertEquals(70, groups.get("L 0.125 -0.400"));
        assertEquals(90, groups.get("L 0.525 -1.800"));
        assertEquals(95, groups.get("L 0.750 0.000"));
        assertEquals(115, groups.get("L 1.650 0.000"));
        assertEquals(80, groups.get("K61 0.750 " + String.format(Locale.ROOT, "%.3f", -7.5 + 0.5 * Math.pow(16.0 / 17, 2))));
        assertEquals(96, groups.get("K61 6.350 -7.500"));
        assertEquals(5 + 5 + 17, groups.size());
        for (TntSpawn t : s) {
            assertEquals(150, t.dy());
            assertEquals(80, t.fuse());
        }
        // S = 1: one flat ring at h 0.25 + one cap ring
        Map<String, Integer> one = groups(nuke("mushroom", 1, 4));
        assertEquals(Map.of("L 0.250 0.000", 70, "K61 0.750 -7.500", 80), one);
    }

    // ------------------------------------------------------------ supernova

    @Test
    void supernovaCountsMatchOrbitalPlus() {
        int[][] expect = {
                {1, 40, 50, 70, 90, 30, 30, 10, 320},
                {5, 64, 80, 112, 145, 48, 48, 16, 513},
                {10, 129, 161, 225, 290, 96, 96, 32, 1029},
                {20, 258, 322, 451, 580, 193, 192, 64, 2060}};
        for (int[] e : expect) {
            int size = e[0];
            for (int s = 0; s < 4; s++) assertEquals(e[1 + s], SupernovaNuke.count(SupernovaNuke.SHELL_BASE[s], size));
            assertEquals(e[5], SupernovaNuke.count(30, size));
            assertEquals(e[6], 2 * SupernovaNuke.count(15, size));
            assertEquals(e[7], SupernovaNuke.count(10, size));
            assertEquals(e[8], SupernovaNuke.total(size));
            assertEquals(e[8], nuke("supernova", size, 5).size());
        }
    }

    @Test
    void supernovaPartsHaveTheRightSpeedsAndPlanes() {
        List<TntSpawn> s = nuke("supernova", 10, 6);
        int i = 0;
        int[] shell = {129, 161, 225, 290};
        double[] speed = {0.3, 0.8, 1.4, 2.1};
        for (int p = 0; p < 4; p++) {
            for (int j = 0; j < shell[p]; j++, i++) {
                TntSpawn t = s.get(i);
                assertEquals(speed[p], Math.sqrt(t.kvx() * t.kvx() + t.kvy() * t.kvy() + t.kvz() * t.kvz()), 1e-9);
            }
        }
        for (int j = 0; j < 96; j++, i++) {
            TntSpawn t = s.get(i);
            assertEquals(0, t.kvy());
            assertEquals(3.8, Math.hypot(t.kvx(), t.kvz()), 1e-9);
        }
        for (int j = 0; j < 48; j++, i++) {
            TntSpawn t = s.get(i);
            assertEquals(0, t.kvz(), "x-y plane");
            assertEquals(2.8, Math.hypot(t.kvx(), t.kvy()), 1e-9);
        }
        for (int j = 0; j < 48; j++, i++) {
            TntSpawn t = s.get(i);
            assertEquals(0, t.kvx(), "z-y plane");
            assertEquals(2.8, Math.hypot(t.kvz(), t.kvy()), 1e-9);
        }
        boolean up = false, down = false;
        for (int j = 0; j < 32; j++, i++) {
            TntSpawn t = s.get(i);
            assertEquals(0, t.kvx());
            assertEquals(0, t.kvz());
            assertTrue(Math.abs(t.kvy()) >= 2 && Math.abs(t.kvy()) <= 4);
            up |= t.kvy() > 0;
            down |= t.kvy() < 0;
        }
        assertTrue(up && down, "axis goes both ways");
        assertEquals(s.size(), i);
        for (TntSpawn t : s) {
            assertEquals(75, t.dy());
            assertEquals(100, t.fuse());
            assertEquals(11, t.kickAge());
            assertEquals(0, t.vx());
            assertEquals(0, t.vy());
        }
        // shells cover the sphere (both hemispheres, all azimuth quadrants)
        int[] quad = new int[8];
        for (int j = 0; j < 805; j++) {
            TntSpawn t = s.get(j);
            quad[(t.kvx() > 0 ? 1 : 0) + (t.kvz() > 0 ? 2 : 0) + (t.kvy() > 0 ? 4 : 0)]++;
        }
        for (int q : quad) assertTrue(q > 60, "octant count " + q);
    }

    // ------------------------------------------------------------- redstone

    @Test
    void redstoneMatchesOrbitalPlus() {
        int[][] expect = {{1, 45}, {5, 270}, {10, 945}, {20, 3420}};
        for (int[] e : expect) {
            assertEquals(e[1], RedstoneNuke.total(e[0]));
            assertEquals(e[1], nuke("redstone", e[0], 7).size());
        }
        Map<String, Integer> g = groups(nuke("redstone", 5, 8));
        // N = 5: rings 15, 30, 45, 60 and the last one 120
        assertEquals(15, g.get(String.format(Locale.ROOT, "K61 0.150 %.3f", -7.75 + 0.75 * Math.pow(4 / 5.0, 2))));
        assertEquals(120, g.get("K61 2.150 -7.750"));
        assertEquals(5, g.size());
        for (TntSpawn t : nuke("redstone", 5, 8)) {
            assertEquals(140.5, t.dy());
            assertEquals(80, t.fuse());
        }
        assertEquals(Map.of(String.format(Locale.ROOT, "K61 0.150 %.3f", -7.75 + 0.75 * 0.25), 15, "K61 0.650 -7.750", 30),
                groups(nuke("redstone", 1, 9)));
    }

    // ----------------------------------------------------------- compressed

    @Test
    void compressedIsSmallDeepAndDeterministic() {
        for (int size : new int[] {1, 5, 10, 31}) {
            List<TntSpawn> s = nuke("compressed", size, 1);
            assertEquals(CompressedNuke.total(size), s.size());
            assertEquals((size + 1) * 19 * 3, s.size());
            assertEquals(bits(s), bits(nuke("compressed", size, 42)), "no randomness");
            for (TntSpawn t : s) {
                assertTrue(Math.hypot(t.dx(), t.dz()) <= CompressedNuke.OUTER_RADIUS + 1e-9);
                assertEquals(0, t.vx());
                assertEquals(0, t.vz());
                assertEquals(CompressedNuke.LAUNCH_VY, t.vy());
                assertFalse(t.hasKick());
            }
        }
        // waves: one every WAVE_GAP ticks, each wave falls further (deeper floor) -> fuse grows, explosions in order
        int prevExplode = -1, prevFuse = 0;
        for (int w = 0; w <= 10; w++) {
            int fuse = CompressedNuke.fuse(w);
            assertTrue(fuse >= prevFuse);
            int explode = w * CompressedNuke.WAVE_GAP + fuse;
            assertTrue(explode > prevExplode + 3, "wave " + w + " goes off after the previous one");
            prevExplode = explode;
            prevFuse = fuse;
        }
        // fall simulation: vanilla gravity/drag, 59 blocks from -1.0 b/t
        int t = CompressedNuke.fallTicks(59, -1.0);
        double v = -1.0, y = 0;
        for (int i = 0; i < t - 1; i++) {
            v -= 0.04;
            y += v;
            v *= 0.98;
        }
        assertTrue(-y < 59, "not there one tick earlier");
    }

    // ---------------------------------------------------------------- default

    @Test
    void defaultIsStillTheTosNuke() {
        assertEquals(805, nuke("default", 10, 1).size());
        assertNotEquals(nuke("default", 10, 1), nuke("default", 10, 2), "default keeps its random angles");
    }

    // ---------------------------------------------------------------- helpers

    /** Launch / kick groups like the compare harness: "L h vy" (launched at spawn) or "K<age> h vy". */
    static Map<String, Integer> groups(List<TntSpawn> s) {
        Map<String, Integer> g = new LinkedHashMap<>();
        for (TntSpawn t : s) {
            String k = t.hasKick()
                    ? String.format(Locale.ROOT, "K%d %.3f %.3f", t.kickAge(), Math.hypot(t.kvx(), t.kvz()), t.kvy())
                    : String.format(Locale.ROOT, "L %.3f %.3f", Math.hypot(t.vx(), t.vz()), t.vy());
            g.merge(k, 1, Integer::sum);
        }
        return g;
    }

    static List<Long> bits(List<TntSpawn> s) {
        List<Long> out = new ArrayList<>();
        for (TntSpawn t : s) {
            for (double d : new double[] {t.dx(), t.dy(), t.dz(), t.vx(), t.vy(), t.vz(), t.kvx(), t.kvy(), t.kvz()}) {
                out.add(Double.doubleToRawLongBits(d));
            }
            out.add((long) t.fuse() << 32 | t.delayTicks() << 8 | (t.kickAge() & 0xff));
        }
        return out;
    }

    @Test
    void oscExplosionSettingsAndTags() {
        var osc = com.toprakeker.unstableweapons.common.config.ArsenalSchemas.SYSTEMS.get("osc").create();
        assertEquals(4.0, osc.getDouble(OscPatternSettings.POWER));
        assertEquals(1.0, osc.getDouble(OscPatternSettings.DAMAGE));
        assertEquals(4096, osc.getInt(OscPatternSettings.STAB_TNT_PER_TICK));
        assertEquals(1000, osc.getInt(OscPatternSettings.STAB_TARGET_MSPT));
        assertNull(osc.set(OscPatternSettings.POWER, "8"));
        assertNotNull(osc.set(OscPatternSettings.POWER, "-1"), "out of range");
        assertNull(OscPatternSettings.powerTag(4.0), "vanilla power: no tag");
        assertNull(OscPatternSettings.damageTag(1.0));
        assertEquals("uw_power=8.0", OscPatternSettings.powerTag(8));
        assertEquals("uw_dmg=3.0", OscPatternSettings.damageTag(3));
        assertEquals(8f, OscPatternSettings.tagValue(java.util.Set.of("toa_nuke", "uw_power=8.0"),
                OscPatternSettings.POWER_TAG_PREFIX, 4f));
        assertEquals(4f, OscPatternSettings.tagValue(java.util.Set.of("toa_nuke"), OscPatternSettings.POWER_TAG_PREFIX, 4f));
        assertEquals(1f, OscPatternSettings.tagValue(java.util.Set.of("uw_dmg=x"), OscPatternSettings.DAMAGE_TAG_PREFIX, 1f));
    }
}
