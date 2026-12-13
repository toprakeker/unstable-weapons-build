package com.toprakeker.unstableweapons.common.weapon;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MagazineTest {

    static MagazineEntry e(int x, String w) {
        return new MagazineEntry("minecraft:overworld", x, 66, -x, w);
    }

    @Test
    void entryRoundTrip() {
        MagazineEntry a = e(12, "nuke");
        assertEquals("minecraft:overworld;12;66;-12;nuke", a.encode());
        assertEquals(a, MagazineEntry.decode(a.encode()));
        assertNull(MagazineEntry.decode("x;1;2;nuke"));
        assertNull(MagazineEntry.decode("minecraft:overworld;a;2;3;nuke"));
        assertEquals("nuke at 12 66 -12", a.describe());
        assertEquals("stab at 1 66 -1 (minecraft:the_nether)", new MagazineEntry("minecraft:the_nether", 1, 66, -1, "stab").describe());
    }

    @Test
    void addRemoveClearCapacity() {
        Magazine m = new Magazine(3);
        assertEquals(1, m.add(e(1, "nuke")));
        assertEquals(2, m.add(e(2, "stab")));
        assertEquals(3, m.add(e(3, "wolf")));
        assertEquals(-1, m.add(e(4, "wolf")));
        assertNull(m.remove(0));
        assertNull(m.remove(4));
        assertEquals("stab", m.remove(2).weapon());
        assertEquals(List.of("nuke", "wolf"), m.entries().stream().map(MagazineEntry::weapon).toList());
        Magazine back = Magazine.decode(m.encode(), 3);
        assertEquals(m.entries(), back.entries());
        assertEquals(2, back.clear());
        assertTrue(back.isEmpty());
        List<String> junk = new ArrayList<>(m.encode());
        junk.add("garbage");
        assertEquals(2, Magazine.decode(junk, 64).size());
    }

    @Test
    void sequenceFiresOneByOneAtTheInterval() {
        List<MagazineEntry> l = List.of(e(1, "nuke"), e(2, "stab"), e(3, "wolf"));
        StrikeSequence s = new StrikeSequence("p", l, 20);
        List<Integer> ticks = new ArrayList<>();
        for (int t = 0; t < 100 && !s.finished(); t++) if (!s.tick().isEmpty()) ticks.add(t);
        assertEquals(List.of(0, 20, 40), ticks);
        assertTrue(s.finished());
        assertEquals(3, s.fired());
    }

    @Test
    void sequenceKill() {
        StrikeSequence s = new StrikeSequence("p", List.of(e(1, "nuke"), e(2, "stab")), 5);
        assertEquals(1, s.tick().size());
        s.kill();
        for (int t = 0; t < 20; t++) assertTrue(s.tick().isEmpty());
        assertTrue(s.finished());
        assertEquals(1, s.fired());
    }

    @Test
    void intervalOneFiresEveryTick() {
        StrikeSequence s = new StrikeSequence("p", List.of(e(1, "a"), e(2, "b")), 1);
        assertEquals(1, s.tick().size());
        assertEquals(1, s.tick().size());
        assertTrue(s.finished());
    }
}
