package com.toprakeker.unstableweapons.common.wither;

import static org.junit.jupiter.api.Assertions.*;

import com.toprakeker.unstableweapons.common.config.ArsenalConfig;
import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.settings.SettingKey;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.settings.SettingsSchema;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The withercannon settings are Orbital Wither Cannon 1.0.8's (README "Config", CannonConfig / CannonSettings). */
class WitherCannonSettingsTest {

    private static final SettingsSchema WC = ArsenalSchemas.SYSTEMS.get("withercannon");

    /** key, default, min, max of Wither Cannon 1.0.8 (CannonConfig.clamp / CannonSettings; skulls max = Paper's). */
    private static final Object[][] WC_108 = {
            {"shots", 10, 1, 100},
            {"skulls", 1500, 1, 2500},
            {"radius", 57.0, 4, 200},
            {"flightTicks", 100, 5, 400},
            {"maxLiveSkulls", 4000, 0, 50000},
            {"extraBlastPower", 2.0, 0, 20},
            {"range", 400.0, 8, 1024},
    };

    @Test
    void everyWitherCannonKeyExistsWithItsDefaultAndLimits() {
        for (Object[] row : WC_108) {
            SettingKey k = WC.get((String) row[0]);
            assertNotNull(k, (String) row[0]);
            assertEquals(((Number) row[1]).doubleValue(), ((Number) k.defaultValue()).doubleValue(), row[0] + " default");
            assertEquals(((Number) row[2]).doubleValue(), k.min(), row[0] + " min");
            assertEquals(((Number) row[3]).doubleValue(), k.max(), row[0] + " max");
        }
        assertEquals(WitherCannonMigration.KEYS, List.of("shots", "skulls", "radius", "flightTicks", "maxLiveSkulls",
                "extraBlastPower", "range"));
    }

    @Test
    void noOrbitalPlusAliasKeysAreLeft() {
        for (String gone : List.of("density", "interval", "shots-amount", "aimRange")) {
            assertTrue(WC.keys().stream().noneMatch(k -> k.path().equals(gone)), gone + " is not a listed key");
        }
    }

    @Test
    void aimRangeIsAnAliasOfRange() {
        Settings s = WC.create();
        assertEquals(400.0, s.getDouble("aimRange"));
        assertNull(s.set("aimRange", "600"));
        assertEquals(600.0, s.getDouble("range"));
        Settings item = s.withOverrides(Map.of("aimRange", "120"));
        assertEquals(120.0, item.getDouble("range"));
        assertFalse(s.toMap().containsKey("aimRange"), "only the real key is saved");
        assertNotNull(s.set("aimRange", "2"), "the alias is validated like range (min 8)");
    }

    @Test
    void perRodRadiusAndShotsOverride() {
        Settings sys = WC.create();
        Settings rod = sys.withOverrides(Map.of("radius", "12", "shots", "1"));
        assertEquals(12.0, rod.getDouble("radius"));
        assertEquals(1, rod.getInt("shots"));
        assertEquals(57.0, sys.getDouble("radius"), "the server value is untouched");
    }

    /** The config section Unstable Weapons 0.1.0 wrote on the lobby servers (law, lobby). */
    private static Map<String, Object> uw010() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", "default");
        m.put("shots", 10);
        m.put("skulls", 1500);
        m.put("radius", 57.0);
        m.put("flightTicks", 100);
        m.put("maxLiveSkulls", 4000);
        m.put("extraBlastPower", 2.0);
        m.put("aimRange", 400.0);
        m.put("delay", 0);
        m.put("density", 1.0);
        m.put("interval", 0);
        m.put("range", 0.0);
        m.put("shots-amount", 0);
        m.put("durability", 1);
        return m;
    }

    @Test
    void legacySectionLoadsWithoutBadValues() {
        ArsenalConfig cfg = new ArsenalConfig();
        Map<String, Object> wc = uw010();
        wc.put("aimRange", 650.0);
        List<String> warnings = cfg.fromTree(Map.of("systems", Map.of("withercannon", wc)));
        Settings s = cfg.system("withercannon");
        assertEquals(650.0, s.getDouble("range"), "old aimRange is the 1.0.8 range");
        assertEquals(57.0, s.getDouble("radius"), "old range=0 meant: use radius");
        assertTrue(warnings.stream().noneMatch(w -> w.contains("bad value")), warnings.toString());
    }

    @Test
    void legacyAliasesAreFoldedIntoTheWitherCannonKeys() {
        Map<String, Object> wc = uw010();
        wc.put("range", 40.0);
        wc.put("shots-amount", 3);
        wc.put("density", 2.0);
        wc.put("interval", 30);
        List<String> notes = WitherCannonMigration.upgradeLegacy(wc);
        assertEquals(400.0, wc.get("range"));
        assertEquals(40.0, wc.get("radius"));
        assertEquals(3, wc.get("shots"));
        assertEquals(2500, wc.get("skulls"), "1500 x 2 clamped to 2500");
        assertFalse(wc.containsKey("interval") || wc.containsKey("density") || wc.containsKey("shots-amount"));
        assertEquals(5, notes.size(), notes.toString());
        assertTrue(WitherCannonMigration.upgradeLegacy(wc).isEmpty(), "current format is left alone");
    }

    @Test
    void lawServerWitherCannonJsonIsImported() {
        // /var/lib/pelican/.../backends/law/config/withercannon.json
        Map<String, Object> law = WitherCannonMigration.values(10, 1500, 57.0, 20, 15000, 4.0, 400.0);
        ArsenalConfig cfg = new ArsenalConfig();
        cfg.fromTree(Map.of("systems", Map.of("withercannon", uw010())));
        Settings s = cfg.system("withercannon");
        List<String> notes = WitherCannonMigration.importWitherCannon(s, law);
        assertEquals(20, s.getInt("flightTicks"));
        assertEquals(15000, s.getInt("maxLiveSkulls"));
        assertEquals(4.0, s.getDouble("extraBlastPower"));
        assertEquals(10, s.getInt("shots"));
        assertEquals(1500, s.getInt("skulls"));
        assertEquals(57.0, s.getDouble("radius"));
        assertEquals(400.0, s.getDouble("range"));
        assertEquals(3, notes.size(), notes.toString());
    }

    @Test
    void importKeepsValuesAlreadyChangedInUnstableWeapons() {
        Settings s = WC.create();
        s.set("radius", "30");
        List<String> notes = WitherCannonMigration.importWitherCannon(s,
                WitherCannonMigration.values(5, 1500, 80.0, 100, 4000, 2.0, 400.0));
        assertEquals(30.0, s.getDouble("radius"), "changed through /orbital settings: kept");
        assertEquals(5, s.getInt("shots"), "still default: taken from withercannon.json");
        assertTrue(notes.stream().anyMatch(n -> n.contains("radius kept")), notes.toString());
    }

    @Test
    void migrationMarkerSurvivesASaveAndLoad() {
        ArsenalConfig a = new ArsenalConfig();
        a.migrations().add(WitherCannonMigration.MARKER);
        a.system("withercannon").set("flightTicks", "20");
        ArsenalConfig b = new ArsenalConfig();
        b.fromTree(a.toTree());
        assertTrue(b.migrations().contains(WitherCannonMigration.MARKER));
        assertEquals(20, b.system("withercannon").getInt("flightTicks"));
        assertFalse(new ArsenalConfig().toTree().containsKey("migrations"), "no empty list in fresh files");
    }
}
