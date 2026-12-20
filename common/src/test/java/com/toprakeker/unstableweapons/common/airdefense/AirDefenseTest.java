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
        assertTrue(v.getBool("ignoreCooldown"));
        assertEquals(1.0, v.getDouble("knockback"));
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
    static final class FakeHost implements AirDefenseField.Host {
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
