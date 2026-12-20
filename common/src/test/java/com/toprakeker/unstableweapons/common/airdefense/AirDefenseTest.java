package com.toprakeker.unstableweapons.common.airdefense;

import static org.junit.jupiter.api.Assertions.*;

import com.toprakeker.unstableweapons.common.HelpText;
import com.toprakeker.unstableweapons.common.config.ArsenalConfig;
import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.menu.MenuWeapons;
import com.toprakeker.unstableweapons.common.menu.SettingLabels;
import com.toprakeker.unstableweapons.common.settings.SettingKey;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.settings.SettingsSchema;
import com.toprakeker.unstableweapons.common.weapon.Category;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class AirDefenseTest {

    @AfterEach
    void cleanUp() {
        AirDefenseField.stopAll();
    }

    private static Settings defaults() {
        return new ArsenalConfig().system(AirDefenseSettings.SYSTEM);
    }

    // ------------------------------------------------------------------ settings

    @Test
    void toprakSDefaultsAndThePrototypeRest() {
        assertNotNull(ArsenalSchemas.SYSTEMS.get(AirDefenseSettings.SYSTEM), "airdefense system registered");
        Settings v = defaults();
        assertEquals(2000.0, v.getDouble("rate"));
        assertEquals(70.0, v.getDouble("maxAlt"), "cloud height 70 above the launch point");
        assertEquals(50.0, v.getDouble("radius"), "radius 50: ~100 blocks across");
        assertEquals(0.0, v.getDouble("launchHeight"));
        assertEquals(6000, v.getInt("maxAlive"));
        assertEquals("tnt", v.getString("mode"));
        assertEquals("grid", v.getString("aim"));
        assertEquals(2.0, v.getDouble("minAlt"));
        assertEquals(65.0, v.getDouble("cone"));
        assertEquals(0.8, v.getDouble("speedMin"));
        assertEquals(1.8, v.getDouble("speedMax"));
        assertEquals(8, v.getInt("fuseMin"));
        assertEquals(40, v.getInt("fuseMax"));
        assertEquals(10.0, v.getDouble("duration"));
        assertEquals(4.0, v.getDouble("power"));
        assertEquals("airborne", v.getString("hurt"));
        assertFalse(v.getBool("ignoreCooldown"), "0.3.1: vanilla hurt cooldown");
        assertEquals(0.7, v.getDouble("knockback"));
        assertEquals(0.6, v.getDouble("damageScale"));
        assertEquals(2.0, v.getDouble("popInterval"));
        assertEquals(0, v.getInt("maxPopsPerTarget"));
        assertTrue(v.getBool("protectShooter"));
        assertFalse(v.getBool("protectTeam"));
        assertEquals(6, v.getInt("soundEvery"));
        assertEquals("large", v.getString("particle"));
        assertEquals(2, v.getInt("smoke"));
        assertEquals(0, v.getInt("delay"));
        assertEquals(1, v.getInt("durability"), "single use like every rod");
    }

    @Test
    void validationRefusesBadValues() {
        Settings v = defaults();
        assertNotNull(v.set("mode", "laser"));
        assertNull(v.set("mode", "direct"));
        assertNotNull(v.set("aim", "x"));
        assertNull(v.set("aim", "free"));
        assertNotNull(v.set("hurt", "players"));
        for (String h : AirDefenseSettings.HURTS) assertNull(v.set("hurt", h), h);
        assertNotNull(v.set("particle", "huge"));
        assertNotNull(v.set("rate", "0"));
        assertNotNull(v.set("rate", "abc"));
        assertNull(v.set("rate", "6000"));
        assertNotNull(v.set("cone", "91"));
        assertNotNull(v.set("fuseMax", "201"));
        assertNotNull(v.set("fuseMin", "0"));
        assertNotNull(v.set("maxAlive", "0"));
        assertNotNull(v.set("power", "-1"));
        assertNotNull(v.set("ignoreCooldown", "maybe"));
        assertNull(v.set("ignoreCooldown", "false"));
        assertNull(v.set("radius", "160"));
        assertNotNull(v.set("radius", "161"));
        assertNotNull(v.set("popInterval", "-0.5"));
        assertNotNull(v.set("popInterval", "61"));
        assertNull(v.set("popInterval", "0"));
        assertNull(v.set("popInterval", "3.5"));
        assertNotNull(v.set("damageScale", "-0.1"));
        assertNotNull(v.set("damageScale", "11"));
        assertNull(v.set("damageScale", "0.25"));
        assertNotNull(v.set("maxPopsPerTarget", "-1"));
        assertNotNull(v.set("maxPopsPerTarget", "1.5"));
        assertNull(v.set("maxPopsPerTarget", "3"));
        assertNotNull(v.set("protectShooter", "sometimes"));
        assertNull(v.set("protectTeam", "true"));
        AirDefenseSettings.Params p = AirDefenseSettings.params(v);
        assertEquals(70, p.popIntervalTicks(), "3.5 s");
        assertEquals(0.25, p.damageScale());
        assertEquals(3, p.maxPops());
        assertTrue(p.protectShooter());
        assertTrue(p.protectTeam());
    }

    // ------------------------------------------------------------------ presets

    @Test
    void presetsSetTheDamageGroupAndNormalIsTheDefault() {
        SettingsSchema s = ArsenalSchemas.SYSTEMS.get(AirDefenseSettings.SYSTEM);
        assertEquals(List.of("light", "normal", "heavy"), s.presets().stream().map(SettingsSchema.Preset::name).toList());
        Settings v = defaults();
        assertTrue(s.matches(s.preset("normal"), v), "the defaults are the Normal preset");
        assertFalse(s.matches(s.preset("heavy"), v));

        assertNull(v.applyPreset("HEAVY"), "case-insensitive");
        assertTrue(v.getBool("ignoreCooldown"));
        assertEquals(0.0, v.getDouble("popInterval"));
        assertEquals(1.0, v.getDouble("damageScale"));
        assertEquals(1.0, v.getDouble("knockback"));
        assertEquals(4.0, v.getDouble("power"));
        assertEquals(0, v.getInt("maxPopsPerTarget"));
        assertEquals(2000.0, v.getDouble("rate"), "visuals untouched");
        assertTrue(v.getBool("protectShooter"), "who is protected is not part of a preset");
        AirDefenseSettings.Params heavy = AirDefenseSettings.params(v);
        assertEquals(0, heavy.popIntervalTicks(), "Heavy = 0.3.0: no pop limit");

        assertNull(v.applyPreset("light"));
        assertEquals(3.0, v.getDouble("power"));
        assertEquals(0.35, v.getDouble("damageScale"));
        assertEquals(4.0, v.getDouble("popInterval"));
        assertEquals(2, v.getInt("maxPopsPerTarget"));
        assertFalse(v.getBool("ignoreCooldown"));
        assertTrue(s.matches(s.preset("light"), v));

        assertNotNull(v.applyPreset("insane"));
        assertTrue(s.matches(s.preset("light"), v), "an unknown preset changes nothing");
        v.reset();
        assertTrue(s.matches(s.preset("normal"), v));
    }

    @Test
    void a030ConfigGetsTheNerfButKeepsChangedValues() {
        Map<String, Object> saved = new java.util.LinkedHashMap<>();
        saved.put("rate", 2000.0);
        saved.put("power", 4.0);
        saved.put("ignoreCooldown", true);
        saved.put("knockback", 1.0);
        saved.put("radius", 30.0);
        ArsenalConfig c = new ArsenalConfig();
        List<String> w = c.fromTree(Map.of("systems", Map.of("airdefense", saved)));
        Settings ad = c.system("airdefense");
        assertFalse(ad.getBool("ignoreCooldown"), "0.3.0 default dropped: " + w);
        assertEquals(0.7, ad.getDouble("knockback"));
        assertEquals(30.0, ad.getDouble("radius"), "a changed value stays");
        assertEquals(2.0, ad.getDouble("popInterval"));
        assertEquals(2, w.size(), w.toString());

        Map<String, Object> changed = new java.util.LinkedHashMap<>(saved);
        changed.put("knockback", 2.5);
        ArsenalConfig c2 = new ArsenalConfig();
        c2.fromTree(Map.of("systems", Map.of("airdefense", changed)));
        assertEquals(2.5, c2.system("airdefense").getDouble("knockback"), "set by the admin: kept");

        // a 0.3.1 file (has popInterval) is loaded as it is, Heavy included
        ArsenalConfig c3 = new ArsenalConfig();
        c3.system("airdefense").applyPreset("heavy");
        ArsenalConfig c4 = new ArsenalConfig();
        assertTrue(c4.fromTree(c3.toTree()).isEmpty());
        assertTrue(c4.system("airdefense").getBool("ignoreCooldown"));
        assertEquals(1.0, c4.system("airdefense").getDouble("knockback"));
    }

    @Test
    void presetGiveOverrideSingleKeysWin() {
        Settings item = defaults().withOverrides(Map.of("preset", "heavy", "knockback", "0.2"));
        assertTrue(item.getBool("ignoreCooldown"));
        assertEquals(1.0, item.getDouble("damageScale"));
        assertEquals(0.2, item.getDouble("knockback"), "a key given with the preset wins");
        Settings bad = defaults().withOverrides(Map.of("preset", "nope", "rate", "500"));
        assertEquals(0.6, bad.getDouble("damageScale"), "unknown preset ignored");
        assertEquals(500, bad.getDouble("rate"));
    }

    @Test
    void presetValuesAreCheckedWhenTheSchemaIsBuilt() {
        SettingsSchema s = new SettingsSchema("x").add(SettingKey.integer("n", 1, 0, 5, "n"));
        assertThrows(IllegalArgumentException.class, () -> s.preset("a", "A", "minecraft:stone", "a", Map.of("n", "9")));
        assertThrows(IllegalArgumentException.class, () -> s.preset("b", "B", "minecraft:stone", "b", Map.of("m", "1")));
        assertThrows(IllegalArgumentException.class, () -> new SettingsSchema("y").add(SettingKey.integer("preset", 1, 0, 5, "p")));
    }

    @Test
    void reversedPairsAreSwappedNotBroken() {
        Settings v = defaults();
        assertNull(v.set("minAlt", "80"));
        assertNull(v.set("maxAlt", "10"));
        assertNull(v.set("fuseMin", "50"));
        assertNull(v.set("fuseMax", "20"));
        assertNull(v.set("speedMin", "3"));
        assertNull(v.set("speedMax", "1"));
        AirDefenseSettings.Params p = AirDefenseSettings.params(v);
        assertEquals(10, p.minAlt());
        assertEquals(80, p.maxAlt());
        assertEquals(20, p.fuseMin());
        assertEquals(50, p.fuseMax());
        assertEquals(1, p.speedMin());
        assertEquals(3, p.speedMax());
    }

    @Test
    void perItemOverridesWorkWithPaperLowerCaseKeys() {
        Settings item = defaults().withOverrides(Map.of("rate", "500", "maxalt", "30", "hurt", "all"));
        AirDefenseSettings.Params p = AirDefenseSettings.params(item);
        assertEquals(500, p.rate());
        assertEquals(30, p.maxAlt());
        assertEquals("all", p.hurt());
        assertEquals(200, p.durationTicks());
    }

    @Test
    void menuHelpAndCategory() {
        assertEquals(Category.WEAPON, Category.of(AirDefenseSettings.WEAPON));
        assertEquals(Category.WEAPON, Category.ofSystem(AirDefenseSettings.SYSTEM));
        assertTrue(MenuWeapons.ORDER.contains(AirDefenseSettings.WEAPON));
        assertEquals("Air Defense", MenuWeapons.name(AirDefenseSettings.WEAPON, null));
        assertEquals("Air Defense", SettingLabels.systemName(AirDefenseSettings.SYSTEM));
        assertFalse(MenuWeapons.description(AirDefenseSettings.WEAPON).isEmpty());
        assertEquals("airdefense 1 rate=500", HelpText.giveExample(AirDefenseSettings.WEAPON));
        SettingsSchema s = ArsenalSchemas.SYSTEMS.get(AirDefenseSettings.SYSTEM);
        for (SettingKey k : s.keys()) {
            SettingLabels.Label l = SettingLabels.of(AirDefenseSettings.SYSTEM, k);
            assertFalse(l.name().contains("."), k.path() + " has a plain name");
        }
        assertEquals("Cloud height", SettingLabels.of(AirDefenseSettings.SYSTEM, s.get("maxAlt")).name());
        for (String k : List.of("popInterval", "damageScale", "maxPopsPerTarget", "protectShooter", "protectTeam", "hurt",
                "knockback", "power", "duration", "rate", "radius", "minAlt", "maxAlt", "launchHeight", "cone", "speedMin",
                "speedMax", "fuseMin", "fuseMax", "mode", "aim", "particle", "smoke", "soundEvery", "maxAlive", "ignoreCooldown", "delay")) {
            assertNotNull(s.get(k), k);
            assertNotNull(SettingLabels.LABELS_FOR_TESTS.get(AirDefenseSettings.SYSTEM + ":" + k), k + " has a hand-written label");
        }
        assertEquals(SettingLabels.Unit.SECONDS, SettingLabels.of(AirDefenseSettings.SYSTEM, s.get("popInterval")).unit());
        assertEquals(SettingLabels.Unit.TIMES, SettingLabels.of(AirDefenseSettings.SYSTEM, s.get("damageScale")).unit());
    }

    // ------------------------------------------------------------------ geometry

    @Test
    void aimLandsOnThePlannedPoint() {
        for (int n : new int[] {1, 8, 25, 40, 120}) {
            double[] v = AirDefenseMath.aim(30, 55, -12, n);
            double[] end = AirDefenseMath.simulate(v[0], v[1], v[2], n);
            assertEquals(30, end[0], 1e-9);
            assertEquals(55, end[1], 1e-9);
            assertEquals(-12, end[2], 1e-9);
        }
    }

    @Test
    void gridShotsStayInsideTheCloud() {
        AirDefenseSettings.Params p = AirDefenseSettings.params(defaults());
        Random rng = new Random(7);
        for (int i = 0; i < 20_000; i++) {
            AirDefenseMath.Shot s = AirDefenseMath.pick(p, rng);
            double h = Math.hypot(s.dx(), s.dz());
            assertTrue(h <= p.radius() + 1e-9, "horizontal " + h);
            assertTrue(s.dy() >= 0.5 && s.dy() <= p.maxAlt() + 0.5, "height " + s.dy());
            assertTrue(s.ticks() >= p.fuseMin() && s.ticks() <= p.fuseMax(), "fuse " + s.ticks());
            double[] end = AirDefenseMath.simulate(s.vx(), s.vy(), s.vz(), s.ticks());
            assertEquals(s.dx(), end[0], 1e-6);
            assertEquals(s.dy(), end[1], 1e-6);
            assertTrue(Math.toDegrees(Math.atan2(h, s.dy())) <= p.cone() + 1e-6, "inside the cone");
        }
    }

    @Test
    void freeShotsFollowTheirFuse() {
        Settings v = defaults();
        v.set("aim", "free");
        AirDefenseSettings.Params p = AirDefenseSettings.params(v);
        Random rng = new Random(3);
        for (int i = 0; i < 2000; i++) {
            AirDefenseMath.Shot s = AirDefenseMath.pick(p, rng);
            assertTrue(s.ticks() >= 8 && s.ticks() <= 40);
            double speed = Math.sqrt(s.vx() * s.vx() + s.vy() * s.vy() + s.vz() * s.vz());
            assertTrue(speed >= 0.8 - 1e-9 && speed <= 1.8 + 1e-9);
            assertTrue(Math.toDegrees(Math.acos(s.vy() / speed)) <= 65 + 1e-6);
        }
    }

    // ------------------------------------------------------------------ damage rules

    @Test
    void hurtRule() {
        assertTrue(AirDefenseMath.hurts("airborne", true, false, false), "glider");
        assertTrue(AirDefenseMath.hurts("airborne", false, false, false), "jumping / falling");
        assertFalse(AirDefenseMath.hurts("airborne", false, true, false), "standing: the shooter at the launch point is safe");
        assertFalse(AirDefenseMath.hurts("airborne", false, false, true), "swimming");
        assertTrue(AirDefenseMath.hurts("gliding", true, false, false));
        assertFalse(AirDefenseMath.hurts("gliding", false, false, false));
        assertTrue(AirDefenseMath.hurts("all", false, true, false));
        assertFalse(AirDefenseMath.hurts("none", true, false, false));
    }

    @Test
    void shooterAndTeamRules() {
        assertTrue(AirDefenseMath.shielded(true, false, true, false), "protectShooter spares the shooter");
        assertFalse(AirDefenseMath.shielded(false, false, true, false), "off: the shooter is hit like anyone");
        assertFalse(AirDefenseMath.shielded(true, false, false, true), "teammates are hit unless protectTeam");
        assertTrue(AirDefenseMath.shielded(true, true, false, true));
        assertFalse(AirDefenseMath.shielded(false, true, true, true), "protectTeam alone does not cover the shooter");
        assertFalse(AirDefenseMath.shielded(true, true, false, false), "strangers are never shielded");
        assertEquals(57f * 0.6f, AirDefenseMath.scaledDamage(4f, 0, 1, 0.6), 1e-4);
        assertEquals(0f, AirDefenseMath.scaledDamage(4f, 0, 1, 0));
    }

    // ------------------------------------------------------------------ pop limiter

    /** Host whose every blast hits one entity, which pops a totem whenever the field does not spare it. */
    static final class PopHost extends FakeHost {
        final List<Long> popTicks = new ArrayList<>();
        @Override public void blast(AirDefenseField f, double x, double y, double z, boolean sound) {
            blasts++;
            for (String id : new String[] {"u-a", "u-b"}) {
                if (f.spares(id)) continue;
                f.hit(id);
                AirDefenseField.onTotemPop(id, id);
                if (id.equals("u-a")) popTicks.add(AirDefenseField.clock());
            }
        }
    }

    @Test
    void popIntervalLimitsPopsPerEntity() {
        Settings v = defaults(); // popInterval 2 s
        v.set("duration", "10");
        PopHost h = new PopHost();
        AirDefenseField f = AirDefenseField.start(h, AirDefenseSettings.params(v), 0, 0, 0, new Random(11));
        run(2000);
        // blasts from tick ~8 to ~240: a pop every 40 ticks at most
        for (int i = 1; i < h.popTicks.size(); i++) assertTrue(h.popTicks.get(i) - h.popTicks.get(i - 1) >= 40, "gap " + h.popTicks);
        assertTrue(f.popsOf("u-a") >= 5 && f.popsOf("u-a") <= 7, "about one pop per 2 s: " + f.popsOf("u-a"));
        assertEquals(f.popsOf("u-a"), f.popsOf("u-b"), "each entity has its own interval");
        assertTrue(f.spared() > 10_000, "the blasts in between are spared: " + f.spared());
        assertTrue(h.summary.contains(", spared "), h.summary);
    }

    @Test
    void heavyHasNoLimitAndMaxPopsCaps() {
        Settings v = defaults();
        v.applyPreset("heavy");
        PopHost h = new PopHost();
        AirDefenseField f = AirDefenseField.start(h, AirDefenseSettings.params(v), 0, 0, 0, new Random(12));
        run(2000);
        assertEquals(20_000, f.popsOf("u-a"), "0.3.0: no limit in the field itself (vanilla lockout does the rest)");
        assertEquals(0, f.spared());

        Settings c = defaults();
        c.set("maxPopsPerTarget", "3");
        c.set("popInterval", "0.5");
        PopHost h2 = new PopHost();
        AirDefenseField f2 = AirDefenseField.start(h2, AirDefenseSettings.params(c), 0, 0, 0, new Random(13));
        run(2000);
        assertEquals(3, f2.popsOf("u-a"), "capped per fountain");
        assertEquals(3, f2.popsOf("u-b"));
    }

    @Test
    void intervalIsSharedByFountainsAndForgottenWhenAllAreDone() {
        Settings v = defaults();
        v.set("popInterval", "60");
        v.set("duration", "1");
        PopHost h1 = new PopHost(), h2 = new PopHost();
        AirDefenseField a = AirDefenseField.start(h1, AirDefenseSettings.params(v), 0, 0, 0, new Random(14));
        AirDefenseField b = AirDefenseField.start(h2, AirDefenseSettings.params(v), 0, 0, 0, new Random(15));
        run(2000);
        assertEquals(1, a.popsOf("u-a") + b.popsOf("u-a"), "one pop in 60 s across both fountains");
        PopHost h3 = new PopHost();
        AirDefenseField c = AirDefenseField.start(h3, AirDefenseSettings.params(v), 0, 0, 0, new Random(16));
        run(2000);
        assertEquals(1, c.popsOf("u-a"), "a new fountain after the others are done starts fresh");
    }

    @Test
    void vanillaExplosionNumbers() {
        assertEquals(57f, AirDefenseMath.damage(4f, 0, 1), 1e-4, "point blank TNT: 57 (before difficulty / armor)");
        assertEquals(0f, AirDefenseMath.damage(4f, 8.01, 1));
        assertEquals((float) ((0.25 + 0.5) / 2 * 7 * 8 + 1), AirDefenseMath.damage(4f, 4, 1), 1e-4);
        assertEquals(1f, AirDefenseMath.damage(4f, 3, 0), 1e-6, "hidden: 1");
        assertEquals(0.5 * 2, AirDefenseMath.knockback(4f, 4, 1, 2), 1e-9);
        double open = AirDefenseMath.exposure(0, 0, 0, 0.6, 1.8, 0.6, 5, 1, 0, (a, b, c, d, e, f) -> true);
        assertEquals(1.0, open, 1e-9);
        double half = AirDefenseMath.exposure(0, 0, 0, 0.6, 1.8, 0.6, 5, 1, 0, (a, b, c, d, e, f) -> b < 0.9);
        assertTrue(half > 0.2 && half < 0.8, "partly covered " + half);
    }

    // ------------------------------------------------------------------ the fountain

    /** Fake platform: counts spawns, removals, blasts. */
    static class FakeHost implements AirDefenseField.Host {
        int spawned, discarded, blasts, sparks;
        final List<double[]> at = new ArrayList<>();
        String summary;

        @Override public Object spawnTnt(double x, double y, double z, double vx, double vy, double vz, int fuse) {
            spawned++;
            return new Object();
        }
        @Override public boolean gone(Object tnt) { return false; }
        @Override public void discard(Object tnt) { discarded++; }
        @Override public void spark(double x, double y, double z, double vx, double vy, double vz) { sparks++; }
        @Override public void launchFx(double x, double y, double z, boolean smoke, boolean sound) { }
        @Override public void blast(AirDefenseField f, double x, double y, double z, boolean sound) {
            blasts++;
            at.add(new double[] {x, y, z});
            if (blasts % 100 == 0) {
                f.hit("Flyer");
                AirDefenseField.onTotemPop("Flyer");
            }
        }
        @Override public void done(AirDefenseField f, String s) { summary = s; }
    }

    private static int run(int maxTicks) {
        int t = 0;
        while (!AirDefenseField.running().isEmpty() && t < maxTicks) {
            AirDefenseField.tickAll(1.0);
            t++;
        }
        return t;
    }

    @Test
    void defaultsAreNotThrottledByMaxAlive() {
        AirDefenseSettings.Params p = AirDefenseSettings.params(defaults());
        FakeHost h = new FakeHost();
        AirDefenseField f = AirDefenseField.start(h, p, 0.5, 57, 0.5, new Random(1));
        int ticks = run(2000);
        assertEquals(20_000, f.launched(), "2000/s for 10 s");
        assertEquals(0, f.skipped(), "maxAlive 6000 does not clamp rate 2000: " + h.summary);
        assertEquals(20_000, h.blasts);
        assertEquals(h.spawned, h.discarded, "every TNT entity is removed by its blast");
        assertTrue(f.peakAlive() < 6000 && f.peakAlive() > 2000, "peak " + f.peakAlive());
        assertTrue(ticks <= 200 + 41, "done right after the last flight: " + ticks);
        assertEquals(200, f.hits());
        assertEquals(200, f.pops());
        assertTrue(h.summary.contains("0 skipped (maxAlive 6000)"), h.summary);
        assertTrue(h.summary.contains("Flyer 200h/200p"), h.summary);
        for (double[] a : h.at) {
            assertTrue(a[1] >= 57 + 0.5 && a[1] <= 57 + 70.5, "blast height " + a[1]);
            assertTrue(Math.hypot(a[0] - 0.5, a[2] - 0.5) <= 51, "inside the radius");
        }
    }

    @Test
    void aSmallCapSkipsAndSaysSo() {
        Settings v = defaults();
        v.set("maxAlive", "600");
        FakeHost h = new FakeHost();
        AirDefenseField f = AirDefenseField.start(h, AirDefenseSettings.params(v), 0, 0, 0, new Random(2));
        run(2000);
        assertTrue(f.skipped() > 5000, "skipped " + f.skipped());
        assertTrue(f.peakAlive() <= 600);
        assertTrue(h.summary.contains("skipped (maxAlive 600)"), h.summary);
    }

    @Test
    void theCapIsSharedByAllFountains() {
        Settings v = defaults();
        v.set("maxAlive", "1000");
        FakeHost h = new FakeHost();
        AirDefenseField.start(h, AirDefenseSettings.params(v), 0, 0, 0, new Random(4));
        AirDefenseField.start(h, AirDefenseSettings.params(v), 200, 0, 0, new Random(5));
        int peak = 0;
        for (int t = 0; t < 300 && !AirDefenseField.running().isEmpty(); t++) {
            AirDefenseField.tickAll(1.0);
            peak = Math.max(peak, AirDefenseField.aliveAll());
        }
        assertTrue(peak <= 1000, "both together " + peak);
    }

    @Test
    void directModeSpawnsNoEntitiesAndStopRemovesTnt() {
        Settings v = defaults();
        v.set("mode", "direct");
        FakeHost h = new FakeHost();
        AirDefenseField.start(h, AirDefenseSettings.params(v), 0, 0, 0, new Random(6));
        run(2000);
        assertEquals(0, h.spawned);
        assertEquals(20_000, h.sparks);
        assertEquals(20_000, h.blasts);

        FakeHost h2 = new FakeHost();
        AirDefenseField.start(h2, AirDefenseSettings.params(defaults()), 0, 0, 0, new Random(8));
        for (int t = 0; t < 30; t++) AirDefenseField.tickAll(1.0);
        int inFlight = AirDefenseField.aliveAll();
        assertTrue(inFlight > 0);
        assertEquals(1, AirDefenseField.stopAll());
        assertEquals(h2.spawned, h2.discarded, "stop removes every TNT in flight");
        assertNull(h2.summary);
    }

    @Test
    void launchPointIsLaunchHeightAboveTheTopFace() {
        Settings v = defaults();
        v.set("launchHeight", "5");
        AirDefenseField f = AirDefenseField.start(new FakeHost(), AirDefenseSettings.params(v), 10.5, 57, -3.5, new Random(9));
        assertEquals(62, f.launchY());
        assertEquals(10.5, f.launchX());
    }
}
