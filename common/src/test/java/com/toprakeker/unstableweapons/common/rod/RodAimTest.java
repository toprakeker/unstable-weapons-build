package com.toprakeker.unstableweapons.common.rod;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RodAimTest {

    /** Flat world: ground at y <= 56, plus extra solid blocks. */
    private static RodAim.Probe flat(Set<String> extra) {
        return (x, y, z) -> y <= 56 || extra.contains(x + "," + y + "," + z) ? RodAim.Cell.SOLID : RodAim.Cell.AIR;
    }

    @Test
    void hitsAFarPillarAtTheLookedAtBlock() {
        Set<String> pillar = new HashSet<>();
        for (int y = 57; y <= 62; y++) pillar.add("120," + y + ",0");
        double ex = 0.5, ey = 57 + 1.62, ez = 0.5;
        double tx = 120.5, ty = 60.5, tz = 0.5;
        int[] hit = RodAim.trace(ex, ey, ez, tx - ex, ty - ey, tz - ez, 512, -64, 319, flat(pillar));
        assertArrayEquals(new int[] {120, 60, 0}, hit);
    }

    @Test
    void groundHitFarAway() {
        // looking down at the ground 150 blocks away (top face centre)
        double ex = 0.5, ey = 58.62, ez = 0.5;
        double tx = 0.5, ty = 56.99, tz = 150.5;
        int[] hit = RodAim.trace(ex, ey, ez, tx - ex, ty - ey, tz - ez, 512, -64, 319, flat(Set.of()));
        assertNotNull(hit);
        assertEquals(56, hit[1]);
        assertEquals(0, hit[0]);
        assertTrue(Math.abs(hit[2] - 150) <= 1, "z " + hit[2]);
    }

    @Test
    void skyOrOutOfRangeIsNull() {
        assertNull(RodAim.trace(0.5, 58.6, 0.5, 0, 1, 0, 512, -64, 319, flat(Set.of())));
        assertNull(RodAim.trace(0.5, 58.6, 0.5, 1, 0.05, 0, 512, -64, 319, flat(Set.of())));
        // ground 150 away but range 100
        assertNull(RodAim.trace(0.5, 58.62, 0.5, 0, 56.99 - 58.62, 150, 100, -64, 319, flat(Set.of())));
        assertNull(RodAim.trace(0.5, 58.62, 0.5, 0, -1, 1, 0, -64, 319, flat(Set.of())));
    }

    @Test
    void stopsAtTheFirstNonAirBlockAndAtUnknownChunks() {
        RodAim.Probe water = (x, y, z) -> y <= 50 ? RodAim.Cell.SOLID : y <= 56 ? RodAim.Cell.SOLID : RodAim.Cell.AIR;
        assertArrayEquals(new int[] {0, 56, 0}, RodAim.trace(0.5, 60, 0.5, 0, -1, 0, 512, -64, 319, water));
        RodAim.Probe unknownPast10 = (x, y, z) -> x > 10 ? RodAim.Cell.UNKNOWN : RodAim.Cell.AIR;
        assertNull(RodAim.trace(0.5, 60, 0.5, 1, 0, 0, 512, -64, 319, unknownPast10));
    }

    @Test
    void eyeBlockIsSkipped() {
        RodAim.Probe allSolid = (x, y, z) -> RodAim.Cell.SOLID;
        assertArrayEquals(new int[] {1, 60, 0}, RodAim.trace(0.5, 60.5, 0.5, 1, 0, 0, 512, -64, 319, allSolid));
    }

    @Test
    void directionMatchesMinecraft() {
        double[] south = RodAim.direction(0, 0);
        assertEquals(0, south[0], 1e-9);
        assertEquals(1, south[2], 1e-9);
        double[] east = RodAim.direction(-90, 0);
        assertEquals(1, east[0], 1e-9);
        double[] down = RodAim.direction(0, 90);
        assertEquals(-1, down[1], 1e-9);
    }

    @Test
    void aimIsPersistedWithTheRod() {
        RodBook book = new RodBook();
        ArmedRod r = book.arm("rod-1", "owner", "Toprak", "nuke", "minecraft:overworld", 3.5, 57.0, 4.5);
        r.aim("minecraft:overworld", new int[] {130, 56, -7});
        RodBook copy = new RodBook();
        assertEquals(0, copy.load(book.toMap()));
        ArmedRod back = copy.get("rod-1");
        assertTrue(back.hasAim());
        assertArrayEquals(new int[] {130, 56, -7}, back.aimBlock());
        assertEquals("minecraft:overworld", back.aimDim());
        assertEquals(3.5, back.x());
        ArmedRod plain = ArmedRod.fromMap("rod-2", Map.of("weapon", "stab", "dim", "minecraft:overworld", "x", 1, "y", 2, "z", 3));
        assertFalse(plain.hasAim());
        assertNull(plain.aimBlock());
    }
}
