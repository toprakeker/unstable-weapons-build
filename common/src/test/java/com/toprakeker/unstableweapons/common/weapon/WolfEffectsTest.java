package com.toprakeker.unstableweapons.common.weapon;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class WolfEffectsTest {

    @Test
    void parsesDefault() {
        List<WolfEffects.Effect> l = WolfEffects.parse(WolfEffects.DEFAULT_TEXT);
        assertEquals(3, l.size());
        assertEquals(new WolfEffects.Effect("minecraft:speed", 3600, 1, false), l.get(0));
        assertEquals(9600, l.get(2).duration());
    }

    @Test
    void addReplaceRemove() {
        String t = WolfEffects.add(WolfEffects.DEFAULT_TEXT, new WolfEffects.Effect("minecraft:glowing", -1, 0, true));
        assertEquals(4, WolfEffects.parse(t).size());
        t = WolfEffects.add(t, new WolfEffects.Effect(WolfEffects.normaliseId("speed"), 100, 4, false));
        List<WolfEffects.Effect> l = WolfEffects.parse(t);
        assertEquals(4, l.size());
        assertEquals(4, l.stream().filter(e -> e.id().equals("minecraft:speed")).findFirst().orElseThrow().amplifier());
        assertNull(WolfEffects.remove(t, "minecraft:haste"));
        t = WolfEffects.remove(t, "glowing");
        assertEquals(3, WolfEffects.parse(t).size());
        assertEquals("none", WolfEffects.encode(List.of()));
        assertTrue(WolfEffects.parse("none").isEmpty());
    }

    @Test
    void durationsAndErrors() {
        assertEquals(-1, WolfEffects.parseDuration("infinite"));
        assertEquals(20, WolfEffects.parseDuration("20"));
        assertThrows(IllegalArgumentException.class, () -> WolfEffects.parseDuration("0"));
        assertNotNull(WolfEffects.validate("minecraft:speed 10"));
        assertNotNull(WolfEffects.validate("minecraft:speed 10 1 maybe"));
        assertNotNull(WolfEffects.validate("Bad Id! 10 1 true"));
        assertNull(WolfEffects.validate("minecraft:speed infinite 255 true"));
        assertEquals("minecraft:speed infinite, amplifier 1", new WolfEffects.Effect("minecraft:speed", -1, 1, false).describe());
    }
}
