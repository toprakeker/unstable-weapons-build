package com.toprakeker.unstableweapons.common.rod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RodBookTest {

    private static final String OW = "minecraft:overworld";

    @Test
    void manyRodsArmedAtOnceEachKeepsItsOwnSpot() {
        RodBook b = new RodBook();
        b.arm("a", "p1", "Steve", "nuke", OW, 10.5, 57, 0.5).move(OW, 10.5, 57, 0.5, true);
        b.arm("b", "p1", "Steve", "stab", OW, -8.2, 57, 3.1).move(OW, -8.2, 57, 3.1, true);
        b.arm("c", "p1", "Steve", "stab", OW, 0.5, 57, 12.7).move(OW, 0.5, 57, 12.7, true);
        assertEquals(3, b.size());
        assertEquals(3, b.ownedBy("p1").size());
        // reel in a different order than cast: each returns its own spot and leaves the others armed
        ArmedRod second = b.disarm("b");
        assertEquals(-8.2, second.x());
        assertEquals("stab", second.weapon());
        assertTrue(b.isArmed("a"));
        assertTrue(b.isArmed("c"));
        assertEquals(10.5, b.disarm("a").x());
        assertEquals(12.7, b.disarm("c").z());
        assertEquals(0, b.size());
        assertNull(b.disarm("a"), "a rod fires once per cast");
    }

    @Test
    void castingTheSameRodAgainReplacesItsBobber() {
        RodBook b = new RodBook();
        b.arm("a", "p1", "S", "nuke", OW, 1, 57, 1);
        b.arm("b", "p1", "S", "nuke", OW, 2, 57, 2);
        b.arm("a", "p1", "S", "nuke", OW, 9, 57, 9);
        assertEquals(2, b.size());
        assertEquals(9, b.get("a").x());
        assertEquals(List.of("b", "a"), b.all().stream().map(ArmedRod::id).toList(), "arming order");
    }

    @Test
    void positionFollowsTheFlightThenFreezesOnLanding() {
        ArmedRod r = new RodBook().arm("a", "p", "S", "stab", OW, 0, 60, 0);
        assertTrue(r.move(OW, 1, 59, 1, false));
        assertFalse(r.landed());
        assertTrue(r.move(OW, 2, 57, 2, true));
        assertTrue(r.landed());
        assertFalse(r.move(OW, 50, 57, 50, true), "landed bobbers do not move");
        assertEquals(2, r.x());
        assertFalse(r.land());
    }

    @Test
    void ownerLeavingMidFlightFreezesTheLastPosition() {
        ArmedRod r = new RodBook().arm("a", "p", "S", "stab", OW, 0, 60, 0);
        r.move(OW, 3, 58, 4, false);
        assertTrue(r.land());
        assertTrue(r.landed());
        assertEquals(3, r.x());
    }

    @Test
    void roundTripThroughTheStateMapKeepsEverything() {
        RodBook b = new RodBook();
        b.arm("a", "p1", "Steve", "nuke", OW, 10.25, 57, -3.75).move(OW, 10.25, 57, -3.75, true);
        ArmedRod c = b.arm("c", "p2", "Alex", "mafia", "minecraft:the_nether", 1, 2, 3);
        c.hook("victim-uuid");
        b.setUses("a", 3);
        Map<String, Object> m = b.toMap();
        // what Fabric NBT / Paper YAML give back: numbers as strings, booleans as bytes
        Map<String, Object> mangled = stringly(m);
        RodBook back = new RodBook();
        assertEquals(0, back.load(mangled));
        assertEquals(2, back.size());
        ArmedRod a = back.get("a");
        assertEquals(10.25, a.x());
        assertEquals(-3.75, a.z());
        assertTrue(a.landed());
        assertEquals("Steve", a.ownerName());
        ArmedRod c2 = back.get("c");
        assertFalse(c2.landed());
        assertEquals("victim-uuid", c2.hooked());
        assertEquals("minecraft:the_nether", c2.dim());
        assertEquals(3, back.usesLeft("a", 64));
    }

    @Test
    void brokenEntriesAreSkippedNotFatal() {
        Map<String, Object> armed = new LinkedHashMap<>();
        armed.put("ok", new RodBook().arm("ok", null, null, "stab", OW, 1, 2, 3).toMap());
        armed.put("bad", Map.of("weapon", "stab"));
        RodBook b = new RodBook();
        assertEquals(1, b.load(Map.of("armed", armed)));
        assertTrue(b.isArmed("ok"));
        assertFalse(b.isArmed("bad"));
        assertEquals(0, b.load(null));
        assertEquals(0, b.size());
    }

    @Test
    void usesLeftTakesTheSmallerOfItemAndServer() {
        RodBook b = new RodBook();
        assertEquals(4, b.usesLeft("r", 4), "no server record yet: the item counts");
        b.setUses("r", 2);
        assertEquals(2, b.usesLeft("r", 4), "a dupe that still says 4 only has 2");
        assertEquals(1, b.usesLeft("r", 1));
        b.setUses("r", -5);
        assertEquals(0, b.usesLeft("r", 4));
        b.forgetUses("r");
        assertEquals(4, b.usesLeft("r", 4));
    }

    @Test
    void clearByOwner() {
        RodBook b = new RodBook();
        b.arm("a", "p1", "S", "stab", OW, 0, 0, 0);
        b.arm("b", "p2", "A", "stab", OW, 0, 0, 0);
        b.arm("c", "p1", "S", "stab", OW, 0, 0, 0);
        Set<String> gone = new HashSet<>();
        b.clear("p1").forEach(r -> gone.add(r.id()));
        assertEquals(Set.of("a", "c"), gone);
        assertEquals(1, b.size());
        assertEquals(1, b.clear(null).size());
        assertEquals(0, b.size());
    }

    @Test
    void usesCountDownAndBreak() {
        RodUses.AfterFire one = RodUses.afterFire(1, false);
        assertEquals(0, one.left());
        assertTrue(one.broken());
        RodUses.AfterFire four = RodUses.afterFire(4, false);
        assertEquals(3, four.left());
        assertFalse(four.broken());
        RodUses.AfterFire inf = RodUses.afterFire(1, true);
        assertFalse(inf.broken());
        assertEquals(1, inf.left());
        assertEquals(63, RodUses.damage(1, false, 64));
        assertEquals(0, RodUses.damage(64, false, 64));
        assertEquals(60, RodUses.damage(4, false, 64));
        assertEquals(0, RodUses.damage(1, true, 64));
        assertEquals(1, RodUses.clamp(0));
        assertEquals(64, RodUses.clamp(99));
    }

    @Test
    void targetIsTheBlockTheBobberRestsOn() {
        // ground at y=56 (top face y=57)
        RodTarget.Probe flat = (x, y, z) -> y > 56;
        assertEquals(56, RodTarget.blockY(3.4, 57.0, -2.2, -64, flat), "resting on the top face");
        assertEquals(56, RodTarget.blockY(3.4, 57.0001, -2.2, -64, flat));
        assertEquals(56, RodTarget.blockY(3.4, 70.3, -2.2, -64, flat), "still in the air: the ground below");
        // a 1-block pillar at 5,57,5 (top face y=58)
        RodTarget.Probe pillar = (x, y, z) -> !(y <= 56 || (x == 5 && z == 5 && y == 57));
        assertEquals(57, RodTarget.blockY(5.5, 58.0, 5.5, -64, pillar));
        assertEquals(56, RodTarget.blockY(-5.5, 58.0, 5.5, -64, pillar), "negative coordinates floor correctly");
        // void: stays at the bobber
        assertEquals(10, RodTarget.blockY(0, 10.5, 0, -64, (x, y, z) -> true));
    }

    @Test
    void giveArgsKeepTheOldOverrideForm() {
        GiveArgs a = GiveArgs.parse("nuke.size=5 nuke.type=rings");
        assertFalse(a.infinite());
        assertEquals("nuke.size=5 nuke.type=rings", a.overrides());
        GiveArgs b = GiveArgs.parse("true nuke.size=5");
        assertTrue(b.infinite());
        assertEquals("nuke.size=5", b.overrides());
        assertTrue(GiveArgs.parse("infinite").infinite());
        assertFalse(GiveArgs.parse("false").infinite());
        assertEquals("", GiveArgs.parse("false").overrides());
        assertFalse(GiveArgs.parse(null).infinite());
        assertNotNull(GiveArgs.split("oops", new LinkedHashMap<>()));
        assertEquals(Map.of("a", "1", "b", "x"), GiveArgs.splitOrEmpty("a=1 b=x"));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> stringly(Map<String, ?> m) {
        Map<String, Object> out = new LinkedHashMap<>();
        m.forEach((k, v) -> {
            if (v instanceof Map<?, ?> inner) out.put(k, stringly((Map<String, ?>) inner));
            else if (v instanceof Boolean bo) out.put(k, bo ? (byte) 1 : (byte) 0);
            else out.put(k, String.valueOf(v));
        });
        return out;
    }
}
