package com.toprakeker.unstableweapons.common.weapon;

import static org.junit.jupiter.api.Assertions.*;

import com.toprakeker.unstableweapons.common.config.ArsenalConfig;
import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.settings.Settings;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WeaponSystemsTest {

    @Test
    void systemsAndDefaults() {
        ArsenalConfig cfg = new ArsenalConfig();
        Settings boss = cfg.system("boss");
        assertEquals("warden", boss.getString("type"));
        assertEquals(50, boss.getInt("amount"));
        assertEquals(20, boss.getInt("delay"));
        assertEquals(20, cfg.system("thorns").getInt("delay"));
        assertEquals(20, cfg.system("thorns").getInt("interval"));
        assertEquals(1, cfg.system("thorns").getInt("durability"));
        assertEquals(20, cfg.system("nullTotem").getInt("delay"));
        assertEquals(200, cfg.system("nullTotem").getInt("windCharges"));
        assertEquals(19, cfg.system("mafia").getInt("depth"));
        assertEquals(200, cfg.system("mafia").getInt("windCharges"));
        assertEquals(20, cfg.system("magazine").getInt("interval"));
        assertEquals(1.0, cfg.system("withercannon").getDouble("density"));
        assertEquals(0.0, cfg.system("railgun").getDouble("accuracy"));
        assertTrue(cfg.global().getBool("totemStasis"));
        for (String sys : ArsenalSchemas.SYSTEMS.keySet()) assertNotNull(cfg.system(sys).schema().get("durability"), sys);
        assertEquals(3, WolfEffects.parse(cfg.system("wolf").getString("effects")).size());
    }

    @Test
    void everyRodIsSingleUseByDefault() {
        ArsenalConfig cfg = new ArsenalConfig();
        for (String sys : java.util.List.of("osc", "withercannon", "wolf", "boss", "mafia", "thorns", "stasis",
                "magazine", "railgun", "nullTotem")) {
            assertNotNull(cfg.system(sys), sys);
        }
        for (String sys : ArsenalSchemas.SYSTEMS.keySet()) {
            assertEquals(1, cfg.system(sys).getInt("durability"), sys + " durability default");
        }
        assertEquals(1, com.toprakeker.unstableweapons.common.rod.RodUses.DEFAULT);
        var after = com.toprakeker.unstableweapons.common.rod.RodUses.afterFire(1, false);
        assertTrue(after.broken());
        assertEquals(0, after.left());
        assertFalse(com.toprakeker.unstableweapons.common.rod.RodUses.afterFire(1, true).broken());
    }

    @Test
    void bossTypeValidated() {
        Settings boss = new ArsenalConfig().system("boss");
        assertNull(boss.set("type", "Creaking"));
        assertEquals("creaking", boss.getString("type"));
        assertNotNull(boss.set("type", "ender_dragon"));
        assertEquals("minecraft:wither", BossTypes.entityId("wither"));
        assertArrayEquals(new double[] {10.5, 67.0, -4.5}, BossTypes.spawnPoint(10, 66, -5));
    }

    @Test
    void witherAliases() {
        assertEquals(10, WeaponSystems.witherShots(10, 0));
        assertEquals(3, WeaponSystems.witherShots(10, 3));
        assertEquals(57.0, WeaponSystems.witherRadius(57, 0));
        assertEquals(50.0, WeaponSystems.witherRadius(57, 50));
        assertEquals(1500, WeaponSystems.witherSkulls(1500, 1.0));
        assertEquals(750, WeaponSystems.witherSkulls(1500, 0.5));
        assertEquals(2500, WeaponSystems.witherSkulls(1500, 10));
    }

    @Test
    void overridesOnNewKeys() {
        Settings boss = new ArsenalConfig().system("boss").withOverrides(Map.of("type", "wither", "amount", "3"));
        assertEquals("wither", boss.getString("type"));
        assertEquals(3, boss.getInt("amount"));
    }

    @Test
    void registerTwiceIsHarmless() {
        WeaponSystems.register();
        WeaponSystems.register();
        assertNotNull(ArsenalSchemas.SYSTEMS.get("boss"));
    }
}
