package com.toprakeker.unstableweapons.common.global;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.settings.SettingKey;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GlobalRulesTest {

    @Test
    void immortalityFloorsAtHalfAHeart() {
        assertEquals(1.0, Immortality.clampedHealth(0.4, false, false));
        assertEquals(1.0, Immortality.clampedHealth(0.0, false, false));
        assertEquals(1.0, Immortality.clampedHealth(-500, false, false));
        assertTrue(Double.isNaN(Immortality.clampedHealth(1.0, false, false)), "exactly half a heart is fine");
        assertTrue(Double.isNaN(Immortality.clampedHealth(7.5, false, false)), "non-lethal hits untouched");
    }

    @Test
    void immortalityLetsTheTotemPop() {
        assertTrue(Double.isNaN(Immortality.clampedHealth(0.0, true, false)), "lethal + totem -> vanilla pop");
        assertTrue(Double.isNaN(Immortality.clampedHealth(-20, true, false)));
        // not lethal: the totem is kept, the floor applies
        assertEquals(1.0, Immortality.clampedHealth(0.5, true, false));
    }

    @Test
    void immortalityNeverBlocksKillOrVoid() {
        assertTrue(Double.isNaN(Immortality.clampedHealth(-1e30, false, true)));
        assertTrue(Double.isNaN(Immortality.clampedHealth(0.5, false, true)));
    }

    @Test
    void immortalityBeforeHitForm() {
        assertTrue(Immortality.mustClamp(20, 1500, false, false));
        assertFalse(Immortality.mustClamp(20, 1500, true, false));
        assertFalse(Immortality.mustClamp(20, 19, false, false));
        assertTrue(Immortality.mustClamp(20, 19.5, false, false));
        assertFalse(Immortality.mustClamp(20, 1e9, false, true));
    }

    @Test
    void ownershipDecisions() {
        String a = "00000000-0000-0000-0000-00000000000a", b = "00000000-0000-0000-0000-00000000000b";
        assertEquals(Ownership.Decision.NORMAL, Ownership.decide(false, a, b, true), "setting off");
        assertEquals(Ownership.Decision.NORMAL, Ownership.decide(false, a, b, false), "setting off, owner offline");
        assertEquals(Ownership.Decision.NORMAL, Ownership.decide(true, a, a, true), "owner fires");
        assertEquals(Ownership.Decision.NORMAL, Ownership.decide(true, a, a.toUpperCase(), true), "uuid case");
        assertEquals(Ownership.Decision.NORMAL, Ownership.decide(true, null, b, true), "no owner recorded");
        assertEquals(Ownership.Decision.NORMAL, Ownership.decide(true, "", b, true));
        assertEquals(Ownership.Decision.NORMAL, Ownership.decide(true, a, null, true), "console / magazine");
        assertEquals(Ownership.Decision.REDIRECT, Ownership.decide(true, a, b, true));
        assertEquals(Ownership.Decision.OWNER_OFFLINE, Ownership.decide(true, a, b, false));
        assertTrue(Ownership.offlineMessage("Toprak").contains("Toprak"));
        assertTrue(Ownership.offlineMessage(null).contains("its owner"));
    }

    @Test
    void proximityRange() {
        assertTrue(Proximity.reaches(false, false, false, 1e12, 50), "disabled: everyone");
        assertTrue(Proximity.reaches(true, true, false, 1e12, 0), "the subject always");
        assertTrue(Proximity.reaches(true, false, true, 50 * 50, 50), "edge of the range");
        assertFalse(Proximity.reaches(true, false, true, 50 * 50 + 0.01, 50));
        assertFalse(Proximity.reaches(true, false, false, 0, 50), "other dimension");
        assertFalse(Proximity.reaches(true, false, true, 1, 0), "range 0 = only the subject");
    }

    @Test
    void proximityKeys() {
        assertTrue(Proximity.isJoinLeaveKey("multiplayer.player.joined"));
        assertTrue(Proximity.isJoinLeaveKey("multiplayer.player.joined.renamed"));
        assertTrue(Proximity.isJoinLeaveKey("multiplayer.player.left"));
        assertFalse(Proximity.isJoinLeaveKey("chat.type.text"));
        assertTrue(Proximity.isDeathKey("death.attack.explosion.player"));
        assertFalse(Proximity.isDeathKey("multiplayer.player.left"));
        assertFalse(Proximity.isDeathKey(null));
    }

    @Test
    void performanceTags() {
        assertTrue(Performance.suppressDrops(true, Set.of("toa_nuke")));
        assertTrue(Performance.suppressDrops(true, List.of("other", "toa_stab")));
        assertTrue(Performance.suppressDrops(true, Set.of("toa_wither_skull")));
        assertFalse(Performance.suppressDrops(false, Set.of("toa_nuke")), "mode off");
        assertFalse(Performance.suppressDrops(true, Set.of("tovek_nuke")), "TOS entities are not ours");
        assertFalse(Performance.suppressDrops(true, Set.of()));
        assertFalse(Performance.suppressDrops(true, null));
    }

    @Test
    void recipeSettingsRejectUnknownItemsOncePlatformPlugsTheRegistry() {
        var g = ArsenalSchemas.GLOBAL.create();
        var old = ArsenalSchemas.itemExists;
        try {
            ArsenalSchemas.itemExists = id -> id.equals("minecraft:tnt") || id.equals("minecraft:diamond");
            assertEquals(null, g.set("recipe.nuke", "minecraft:tnt*16,minecraft:diamond*1"));
            assertTrue(g.set("recipe.nuke", "zz_not_a_valid_value") != null);
            assertTrue(g.set("recipe.stab", "minecraft:tnt*3,minecraft:nope*1").contains("minecraft:nope"));
            assertEquals("minecraft:tnt*16,minecraft:diamond*1", g.getString("recipe.nuke"), "bad values leave the old one");
        } finally {
            ArsenalSchemas.itemExists = old;
        }
    }

    @Test
    void globalSchemaHasEveryGlobalKeyWithOrbitalPlusDefaults() {
        var g = ArsenalSchemas.GLOBAL;
        for (String k : List.of(GlobalKeys.PERFORMANCE_MODE, GlobalKeys.ORBITAL_OWNERSHIP, GlobalKeys.PEARL_DISAPPEAR,
                GlobalKeys.DEATH_SOUND, GlobalKeys.DEATH_KICK, GlobalKeys.PROXIMITY, GlobalKeys.PROXIMITY_RANGE)) {
            SettingKey key = g.get(k);
            assertTrue(key != null, "missing global key " + k);
        }
        // observed Orbital+ defaults (reference/observed/spec.md section 1)
        assertEquals(Boolean.FALSE, g.get(GlobalKeys.PERFORMANCE_MODE).defaultValue());
        assertEquals(Boolean.FALSE, g.get(GlobalKeys.ORBITAL_OWNERSHIP).defaultValue());
        assertEquals(Boolean.FALSE, g.get(GlobalKeys.PEARL_DISAPPEAR).defaultValue());
        assertEquals(Boolean.TRUE, g.get(GlobalKeys.DEATH_SOUND).defaultValue());
        assertEquals(Boolean.FALSE, g.get(GlobalKeys.DEATH_KICK).defaultValue());
        assertEquals(Boolean.FALSE, g.get(GlobalKeys.PROXIMITY).defaultValue());
        assertEquals(50.0, ((Number) g.get(GlobalKeys.PROXIMITY_RANGE).defaultValue()).doubleValue());
        // OSC multi-dimensional default (ARCHITECTURE.md): enabled
        assertEquals(Boolean.TRUE, ArsenalSchemas.SYSTEMS.get(ArsenalSchemas.OSC).get("multi-dimensional").defaultValue());
    }
}
