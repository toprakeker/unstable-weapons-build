package com.toprakeker.unstableweapons.common.weapon;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ThornsAndVoidTest {

    @Test
    void firstHitAfterDelayThenEveryInterval() {
        ThornsSchedule s = new ThornsSchedule(20, 20, 0);
        List<Integer> hits = new ArrayList<>();
        for (int t = 1; t <= 100; t++) if (s.tick()) hits.add(t);
        assertEquals(List.of(20, 40, 60, 80, 100), hits);
        assertEquals(5, s.hits());
    }

    @Test
    void durationStopsTheMachine() {
        ThornsSchedule s = new ThornsSchedule(5, 10, 25);
        List<Integer> hits = new ArrayList<>();
        for (int t = 1; t <= 200; t++) if (s.tick()) hits.add(t);
        assertEquals(List.of(5, 15, 25), hits);
        assertTrue(s.expired());
    }

    @Test
    void zeroDelayHitsOnTheFirstTick() {
        ThornsSchedule s = new ThornsSchedule(0, 3, 0);
        assertTrue(s.tick());
        assertFalse(s.tick());
        assertFalse(s.tick());
        assertTrue(s.tick());
    }

    @Test
    void damageRange() {
        assertEquals(3.3f, ThornsSchedule.damage(3.3, 4.0, 0), 1e-6);
        assertEquals(3.65f, ThornsSchedule.damage(3.3, 4.0, 0.5), 1e-6);
        assertEquals(3.65f, ThornsSchedule.damage(4.0, 3.3, 0.5), 1e-6);
    }

    @Test
    void voidY() {
        assertEquals(-83.0, VoidRule.voidY(-64, 19));
        assertEquals(-19.0, VoidRule.voidY(0, 19));
        double[][] o = VoidRule.windChargeOffsets(200, new SplittableRandom(1));
        assertEquals(200, o.length);
        for (double[] v : o) {
            assertTrue(Math.abs(v[0]) <= 1 && Math.abs(v[2]) <= 1);
            assertEquals(0, v[1]);
        }
    }

    @Test
    void uuidLists() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        boolean[] f = new boolean[1];
        String s = UuidList.add("", a, "Alice", f);
        assertTrue(f[0]);
        s = UuidList.add(s, b, "Bob", f);
        s = UuidList.add(s, a, "Alice", f);
        assertFalse(f[0]);
        assertEquals(2, UuidList.parse(s).size());
        assertEquals("Bob", UuidList.parse(s).get(1).name());
        s = UuidList.remove(s, a, f);
        assertTrue(f[0]);
        assertEquals(List.of(b), UuidList.parse(s).stream().map(UuidList.Entry::id).toList());
        assertEquals(1, UuidList.parse(b + ",not-a-uuid," + b).size());
    }
}
