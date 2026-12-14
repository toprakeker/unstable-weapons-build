package com.toprakeker.unstableweapons.common.pattern;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class PatternsTest {

    @Test
    void defaultsAreRegisteredFirst() {
        assertEquals("default", Patterns.NUKES.defaultEntry().id());
        assertEquals("default", Patterns.STABS.defaultEntry().id());
        assertEquals(List.of("default", "scatter"), Patterns.WITHERS.ids());
        assertSame(Patterns.NUKES.defaultEntry(), Patterns.NUKES.getOrDefault("nope"));
        assertNull(Patterns.NUKES.get("nope"));
    }

    @Test
    void defaultNukeIsTheTosNuke() {
        List<TntSpawn> s = Patterns.NUKES.get("default").spawns(NukeParams.TOS_DEFAULT, new SplittableRandom(1));
        assertEquals(NukePattern.total(10), s.size());
        assertEquals(805, s.size()); // 1 + 84 + 50 + 4*70 + 90 + 3*100
        TntSpawn centre = s.get(0);
        assertEquals(0, centre.vx());
        assertEquals(0, centre.vz());
        for (TntSpawn t : s) {
            assertEquals(0, t.dx());
            assertEquals(72, t.dy());
            assertEquals(0, t.dz());
            assertEquals(-0.03, t.vy());
            assertEquals(80, t.fuse());
            assertEquals(0, t.delayTicks());
        }
        // ring 1 speed
        TntSpawn r1 = s.get(1);
        assertEquals(NukePattern.ringSpeed(1), Math.hypot(r1.vx(), r1.vz()), 1e-12);
    }

    @Test
    void defaultStabIsOneColumn() {
        List<StabColumn> c = Patterns.STABS.get("default").columns(StabParams.defaults(0));
        assertEquals(List.of(new StabColumn(0, 0, 4, 0)), c);
    }

    @Test
    void duplicateIdsAreRejected() {
        PatternRegistry<NukeType> r = new PatternRegistry<>("x");
        r.register(new DefaultNuke());
        assertThrows(IllegalArgumentException.class, () -> r.register(new DefaultNuke()));
    }
}
