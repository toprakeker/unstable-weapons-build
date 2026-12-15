package com.toprakeker.unstableweapons.common.wither;

import static org.junit.jupiter.api.Assertions.*;

import com.toprakeker.unstableweapons.common.pattern.Patterns;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class WitherTypeTest {

    @Test
    void defaultIsDeterministicAndHasTheExtraBlast() {
        WitherType t = Patterns.WITHERS.get("default");
        List<DomePath.Lane> a = t.lanes(1500, 55, new SplittableRandom(1));
        List<DomePath.Lane> b = t.lanes(1500, 55, new SplittableRandom(999));
        assertEquals(a, b, "no randomness in the default salvo");
        assertEquals(DomePath.lanes(1500, 55), a);
        assertTrue(t.extraBlast());
    }

    @Test
    void scatterKeepsEveryRingButRandomisesAzimuths() {
        WitherType t = Patterns.WITHERS.get("scatter");
        assertFalse(t.extraBlast(), "scatter uses plain vanilla skull explosions");
        List<DomePath.Lane> even = DomePath.lanes(1500, 55);
        List<DomePath.Lane> s1 = t.lanes(1500, 55, new SplittableRandom(1));
        List<DomePath.Lane> s2 = t.lanes(1500, 55, new SplittableRandom(2));
        assertEquals(even.size(), s1.size());
        assertNotEquals(s1, s2);
        int moved = 0;
        for (int i = 0; i < even.size(); i++) {
            DomePath.Lane e = even.get(i), s = s1.get(i);
            assertEquals(e.y(), s.y(), 1e-12, "polar angle (ring) unchanged");
            assertEquals(1.0, s.x() * s.x() + s.y() * s.y() + s.z() * s.z(), 1e-9, "unit direction");
            if (Math.abs(e.x() - s.x()) > 1e-6 || Math.abs(e.z() - s.z()) > 1e-6) moved++;
        }
        assertEquals(0.0, s1.get(0).x(), 1e-12);
        assertEquals(-1.0, s1.get(0).y(), 1e-12);
        assertTrue(moved > even.size() * 0.9, "azimuths are re-rolled");
    }

    @Test
    void perItemRadiusKeepsDensityAndSpeed() {
        var sys = com.toprakeker.unstableweapons.common.config.ArsenalSchemas.SYSTEMS.get("withercannon").create();
        var item = sys.withOverrides(java.util.Map.of("radius", "12", "shots", "1"));
        WitherParams p = WitherParams.of(sys, item);
        assertEquals(57, p.radius());
        assertEquals(1, p.shots());
        assertEquals(66, p.skullsFor(item.getDouble("radius")), "1500 * (12/57)^2");
        assertEquals(WitherParams.of(sys, sys).speed(), p.speed(), 1e-12);
    }

    @Test
    void paramsMatchWitherCannon108() {
        WitherParams p = new WitherParams(10, 1500, 57, 100, 4000, 2f);
        assertEquals(1500, p.skullsFor(57));
        assertEquals(57 / Math.tan(Math.toRadians(55)), p.heightFor(57), 1e-9);
        assertEquals(94, p.intervalFor(57));
    }

    @Test
    void defaultNeverTouchesTheRngAndScatterOnlyJittersAzimuth() {
        java.util.random.RandomGenerator boom = () -> { throw new AssertionError("default must not use the rng"); };
        List<DomePath.Lane> a = Patterns.WITHERS.get("default").lanes(1200, 55, boom);
        List<DomePath.Lane> b = Patterns.WITHERS.get("default").lanes(1200, 55, boom);
        assertEquals(a, b, "every salvo identical");
        for (int i = 0; i < a.size(); i++) {
            assertEquals(Double.doubleToRawLongBits(a.get(i).x()), Double.doubleToRawLongBits(b.get(i).x()));
            assertEquals(Double.doubleToRawLongBits(a.get(i).z()), Double.doubleToRawLongBits(b.get(i).z()));
        }
        WitherType scatter = Patterns.WITHERS.get("scatter");
        assertEquals(scatter.lanes(1200, 55, new SplittableRandom(7)), scatter.lanes(1200, 55, new SplittableRandom(7)),
                "scatter is random only through the rng it is given");
        // same horizontal distance from the axis as the even lane (= same landing ring), only the azimuth moves
        List<DomePath.Lane> s = scatter.lanes(1200, 55, new SplittableRandom(8));
        for (int i = 0; i < a.size(); i++) {
            assertEquals(Math.hypot(a.get(i).x(), a.get(i).z()), Math.hypot(s.get(i).x(), s.get(i).z()), 1e-12);
        }
    }
}
