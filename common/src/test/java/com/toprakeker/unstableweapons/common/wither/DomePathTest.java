package com.toprakeker.unstableweapons.common.wither;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class DomePathTest {

    static final double H = 24, ANGLE = 60;
    static final int FLIGHT = 40;

    @Test
    void everySkullStartsAtTheSameApex() {
        double v = DomePath.speedFor(H, ANGLE, FLIGHT);
        for (DomePath.Lane l : DomePath.lanes(240, ANGLE)) {
            double[] p = DomePath.at(l, H, v, 0);
            assertEquals(0, p[0], 1e-9);
            assertEquals(H, p[1], 1e-9);
            assertEquals(0, p[2], 1e-9);
        }
    }

    @Test
    void directionsCoverTheDownwardCap() {
        List<DomePath.Lane> lanes = DomePath.lanes(240, ANGLE);
        assertEquals(240, lanes.size());
        double minY = -Math.cos(Math.toRadians(ANGLE));
        for (DomePath.Lane l : lanes) {
            assertEquals(1, Math.sqrt(l.x() * l.x() + l.y() * l.y() + l.z() * l.z()), 1e-9);
            assertTrue(l.y() <= minY + 1e-9, "no direction flatter than the rim angle");
        }
        assertTrue(lanes.stream().anyMatch(l -> l.y() == -1));
    }

    @Test
    void salvoIsAlwaysABowlCentredOnTheApex() {
        double v = DomePath.speedFor(H, ANGLE, FLIGHT);
        for (double t : new double[] {3, 10, 18}) {
            for (DomePath.Lane l : DomePath.lanes(240, ANGLE)) {
                double[] p = DomePath.at(l, H, v, t);
                double r = Math.sqrt(p[0] * p[0] + (p[1] - H) * (p[1] - H) + p[2] * p[2]);
                assertEquals(v * t, r, 1e-9);
                assertTrue(p[1] <= H + 1e-9, "upper half cut away");
            }
        }
    }

    @Test
    void directionNeverChanges() {
        double v = DomePath.speedFor(H, ANGLE, FLIGHT);
        DomePath.Lane l = DomePath.lanes(240, ANGLE).get(200);
        double[] a = DomePath.at(l, H, v, 5), b = DomePath.at(l, H, v, 25);
        double dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        assertEquals(l.x(), dx / len, 1e-9);
        assertEquals(l.y(), dy / len, 1e-9);
        assertEquals(l.z(), dz / len, 1e-9);
    }

    @Test
    void centreLandsFirstRimLandsLastAtFlightEnd() {
        double v = DomePath.speedFor(H, ANGLE, FLIGHT);
        List<DomePath.Lane> lanes = DomePath.lanes(240, ANGLE);
        double centre = DomePath.landTicks(lanes.get(0), H, v);
        double rim = lanes.stream().mapToDouble(l -> DomePath.landTicks(l, H, v)).max().orElseThrow();
        assertTrue(centre < rim);
        assertEquals(FLIGHT, rim, 1e-6);
        assertEquals(FLIGHT * Math.cos(Math.toRadians(ANGLE)), centre, 1e-6);
    }

    @Test
    void nextSalvoLeavesBeforeThePreviousLands() {
        assertEquals(34, DomePath.salvoInterval(40, 6));
        assertEquals(1, DomePath.salvoInterval(5, 10));
    }
}
