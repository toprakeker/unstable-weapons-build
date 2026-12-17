package com.toprakeker.unstableweapons.common.resonator;

import static org.junit.jupiter.api.Assertions.*;

import com.toprakeker.unstableweapons.common.HelpText;
import com.toprakeker.unstableweapons.common.config.ArsenalConfig;
import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.menu.MenuWeapons;
import com.toprakeker.unstableweapons.common.menu.SettingLabels;
import com.toprakeker.unstableweapons.common.resonator.ResonatorHost.Outcome;
import com.toprakeker.unstableweapons.common.settings.SettingKey;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.settings.SettingsSchema;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ResonatorTest {

    // ------------------------------------------------------------------ settings

    @Test
    void settingsDefaultsAndLimits() {
        SettingsSchema s = ArsenalSchemas.SYSTEMS.get(ResonatorSettings.SYSTEM);
        assertNotNull(s, "resonator system registered");
        Settings v = new ArsenalConfig().system(ResonatorSettings.SYSTEM);
        assertEquals(36, v.getInt("radius"));
        assertEquals(1, v.getInt("pulses"));
        assertEquals(40, v.getInt("pulseInterval"));
        assertEquals(1000.0, v.getDouble("damage"));
        assertEquals(60, v.getInt("maxHitsPerTick"));
        assertTrue(v.getBool("affectPlayers"));
        assertTrue(v.getBool("affectMobs"));
        assertTrue(v.getBool("excludeTeam"));
        assertEquals(100, v.getInt("particles"));
        assertEquals(1.0, v.getDouble("soundVolume"));
        assertEquals(0, v.getInt("delay"));
        assertEquals(1, v.getInt("durability"), "single use like every rod");
        SettingKey pulses = s.get("pulses"), interval = s.get("pulseInterval");
        assertEquals(1, pulses.min());
        assertEquals(10, pulses.max());
        assertEquals(11, interval.min(), "pulses at least 11 ticks apart (hurt cooldown)");
        assertNotNull(v.set("pulseInterval", "10"), "10 is refused");
        assertNull(v.set("pulseInterval", "11"));
        assertNotNull(v.set("pulses", "11"));
        assertNull(v.set("pulses", "4"));
        assertNotNull(v.set("particles", "101"));
    }

    @Test
    void perItemOverridesAndParams() {
        Settings base = new ArsenalConfig().system(ResonatorSettings.SYSTEM);
        Settings item = base.withOverrides(Map.of("pulses", "4", "radius", "20"));
        ResonatorSettings.Params p = ResonatorSettings.params(item, false);
        assertEquals(4, p.pulses());
        assertEquals(20, p.radius());
        assertEquals(40, p.interval());
        assertEquals(1.0, p.particleFactor());
        assertEquals(0.5, ResonatorSettings.params(item, true).particleFactor(), "performance mode halves particles");
        assertEquals(1, base.getInt("pulses"), "the server value is untouched");
        // Paper keeps item overrides as lower-case NamespacedKeys
        Settings paperItem = base.withOverrides(Map.of("pulseinterval", "20", "maxhitspertick", "5", "excludeteam", "false"));
        assertEquals(20, paperItem.getInt("pulseInterval"));
        assertEquals(5, paperItem.getInt("maxHitsPerTick"));
        assertFalse(paperItem.getBool("excludeTeam"));
    }

    @Test
    void whoIsHit() {
        ResonatorSettings.Params all = params(1, 40, 60, true, true, true);
        assertFalse(ResonatorRules.eligible(false, false, false, true, false, all), "shooter always spared");
        assertFalse(ResonatorRules.eligible(true, false, false, true, false, params(1, 40, 60, true, true, false)));
        assertFalse(ResonatorRules.eligible(false, false, false, false, true, all), "team spared");
        assertTrue(ResonatorRules.eligible(false, false, false, false, true, params(1, 40, 60, true, true, false)),
                "excludeTeam off: team is hit");
        assertFalse(ResonatorRules.eligible(false, false, true, false, false, all), "armor stands never");
        assertFalse(ResonatorRules.eligible(true, true, false, false, false, all), "creative / spectator never");
        assertTrue(ResonatorRules.eligible(true, false, false, false, false, all));
        assertFalse(ResonatorRules.eligible(true, false, false, false, false, params(1, 40, 60, false, true, true)));
        assertFalse(ResonatorRules.eligible(false, false, false, false, false, params(1, 40, 60, true, false, true)));
        assertTrue(ResonatorRules.eligible(false, false, false, false, false, all));
    }

    // ------------------------------------------------------------------ army + sequence simulation

    @Test
    void armyIsSonicProtos() {
        List<TestArmy.Member> a = TestArmy.layout(1000, 1.5);
        assertArrayEquals(new int[] {223, 264, 263, 250}, TestArmy.perClass(a));
        double maxR = a.stream().mapToDouble(m -> Math.hypot(m.dx(), m.dz())).max().orElse(0);
        assertTrue(maxR < 36, "every zombie inside the default radius: " + maxR);
    }

    @Test
    void fourPulsesKillTheWholeArmyOneTotemClassPerPulse() {
        Sim sim = new Sim(TestArmy.layout(1000, 1.5));
        ResonatorSequence seq = sim.run(params(4, 40, 60, true, true, true));
        assertArrayEquals(new int[] {223, 264, 263, 250}, seq.deathsPerPulse());
        assertArrayEquals(new int[] {1000, 777, 513, 250}, seq.targetsPerPulse());
        assertEquals(0, sim.alive());
        assertEquals(0, seq.totals()[3], "no hit swallowed by the hurt cooldown");
        assertTrue(sim.maxHitsInOneTick <= 60, "cap " + sim.maxHitsInOneTick);
        assertTrue(sim.log.stream().anyMatch(l -> l.contains("pulse 1/4") && l.contains("deaths 223, survived 777")), sim.log.toString());
        assertTrue(sim.log.stream().anyMatch(l -> l.contains("pulse 4/4") && l.contains("deaths 250, survived 0")), sim.log.toString());
        // first hit when the dome starts, after the charge, drop and shriek
        assertTrue(sim.firstHitTick >= ResonatorSequence.DOME0, "first hit " + sim.firstHitTick);
    }

    @Test
    void shortestIntervalStillLandsEveryPulse() {
        Sim sim = new Sim(TestArmy.layout(1000, 1.5));
        ResonatorSequence seq = sim.run(params(4, 11, 60, true, true, true));
        assertArrayEquals(new int[] {223, 264, 263, 250}, seq.deathsPerPulse());
        assertEquals(0, sim.alive());
        assertEquals(0, seq.totals()[3]);
        assertTrue(sim.minGap >= ResonatorSequence.MIN_GAP, "min gap " + sim.minGap);
    }

    @Test
    void onePulsePopsOneTotem() {
        Sim sim = new Sim(TestArmy.layout(1000, 1.5));
        ResonatorSequence seq = sim.run(params(1, 40, 60, true, true, true));
        assertArrayEquals(new int[] {223}, seq.deathsPerPulse());
        assertEquals(777, sim.alive());
        assertEquals(1, sim.log.stream().filter(l -> l.startsWith("resonator #")).count());
    }

    @Test
    void targetsOutsideTheRadiusAreSafeAndCapRespected() {
        Sim sim = new Sim(TestArmy.layout(400, 3.0)); // 20x20, 57 wide: corners outside radius 20
        ResonatorSequence seq = sim.run(params(1, 40, 7, true, true, true, 20));
        int inside = (int) sim.targets.stream().filter(t -> Math.hypot(t.x - 0.5, t.z - 0.5) <= 20).count();
        assertEquals(inside, seq.targetsPerPulse()[0]);
        assertTrue(sim.maxHitsInOneTick <= 7);
    }

    @Test
    void particlesAndSoundsFollowTheirSettings() {
        Sim off = new Sim(TestArmy.layout(10, 2));
        off.run(new ResonatorSettings.Params(36, 1, 40, 1000, 60, true, true, true, 0.0, 0f));
        assertEquals(0, off.particles);
        assertEquals(0, off.sounds);
        Sim full = new Sim(TestArmy.layout(10, 2));
        full.run(new ResonatorSettings.Params(36, 1, 40, 1000, 60, true, true, true, 1.0, 1f));
        Sim half = new Sim(TestArmy.layout(10, 2));
        half.run(new ResonatorSettings.Params(36, 1, 40, 1000, 60, true, true, true, 0.5, 2f));
        assertTrue(full.particles > 0 && full.sounds > 0);
        assertTrue(half.particles < full.particles * 0.65 && half.particles > full.particles * 0.35,
                half.particles + " vs " + full.particles);
        assertEquals(full.sounds, half.sounds);
        assertEquals(full.maxVolume * 2, half.maxVolume, 1e-6);
    }

    // ------------------------------------------------------------------ menus / help

    @Test
    void menuAndHelpKnowTheResonator() {
        assertEquals("Sonic Resonator", MenuWeapons.name("resonator", null));
        assertEquals("Sonic Resonator", SettingLabels.systemName("resonator"));
        assertTrue(MenuWeapons.ORDER.contains("resonator"));
        SettingsSchema s = ArsenalSchemas.SYSTEMS.get("resonator");
        for (SettingKey k : s.keys()) assertFalse(SettingLabels.of("resonator", k).name().isBlank(), k.path());
        List<String> ids = new ArrayList<>(List.of("nuke", "stab", "wolf", "stasis", "railgun", "wither", "boss",
                "mafia", "thorns", "nulltotem", "stasistotem", "magazine", "resonator"));
        var page = HelpText.page(1, ids, new HelpText.Viewer("toprakeker", true, true));
        assertTrue(page.size() <= HelpText.MAX_LINES);
        List<String> sug = page.stream().flatMap(l -> l.segs().stream()).map(HelpText.Seg::suggest)
                .filter(x -> x != null).collect(Collectors.toList());
        assertTrue(sug.contains("/orbital give toprakeker resonator 1 pulses=4"), sug.toString());
        assertTrue(sug.contains("/orbital give toprakeker nuke rings"), sug.toString());
        assertTrue(sug.contains("/orbital give toprakeker magazine"), sug.toString());
        Settings v = new ArsenalConfig().system("resonator");
        var wp = HelpText.weapon("resonator", "Sonic Resonator", s, k -> String.valueOf(v.get(k)), new HelpText.Viewer("t", true, true));
        String t = wp.stream().map(HelpText.Line::plain).collect(Collectors.joining("\n"));
        assertTrue(t.contains("radius = 36"), t);
        assertTrue(t.contains("pulses = 1"), t);
    }

    // ------------------------------------------------------------------ helpers

    private static ResonatorSettings.Params params(int pulses, int interval, int cap, boolean players, boolean mobs, boolean team) {
        return params(pulses, interval, cap, players, mobs, team, 36);
    }

    private static ResonatorSettings.Params params(int pulses, int interval, int cap, boolean players, boolean mobs, boolean team, double r) {
        return new ResonatorSettings.Params(r, pulses, interval, 1000, cap, players, mobs, team, 1.0, 1f);
    }

    /** Vanilla damage model of the test army: 20 HP, hurt cooldown 20 (blocks while > 10), totem pop = 1 HP. */
    private static final class Sim implements ResonatorHost {
        final List<Zombie> targets = new ArrayList<>();
        final List<String> log = new ArrayList<>();
        int now, particles, sounds, maxHitsInOneTick, hitsThisTick, firstHitTick = -1, minGap = Integer.MAX_VALUE;
        double maxVolume;
        final Map<UUID, Integer> lastHit = new HashMap<>();

        Sim(List<TestArmy.Member> army) {
            for (TestArmy.Member m : army) targets.add(new Zombie(m.dx() + 0.5, 57, m.dz() + 0.5, m.totems()));
        }

        ResonatorSequence run(ResonatorSettings.Params p) {
            ResonatorSequence seq = new ResonatorSequence(this, 0.5, 57, 0.5, p, 1);
            for (now = 0; now < 5000 && !seq.done(); now++) {
                hitsThisTick = 0;
                seq.tick();
                maxHitsInOneTick = Math.max(maxHitsInOneTick, hitsThisTick);
            }
            assertTrue(seq.done(), "sequence ended");
            return seq;
        }

        int alive() {
            return (int) targets.stream().filter(t -> t.hp > 0).count();
        }

        @Override
        public void particle(Particle p, double x, double y, double z, int count, double dx, double dy, double dz, double speed) {
            particles += Math.max(1, count);
        }

        @Override
        public void sound(Sound s, double x, double y, double z, float volume, float pitch) {
            sounds++;
            maxVolume = Math.max(maxVolume, volume);
        }

        @Override
        public List<? extends Target> scan(double cx, double cz, double radius, double y0, double y1) {
            List<Zombie> out = new ArrayList<>();
            for (Zombie t : targets) if (t.hp > 0 && Math.hypot(t.x - cx, t.z - cz) <= radius && t.y >= y0 && t.y <= y1) out.add(t);
            return out;
        }

        @Override
        public void log(String line) {
            log.add(line);
        }

        final class Zombie implements Target {
            final UUID id = UUID.randomUUID();
            final double x, y, z;
            int totems;
            double hp = 20, lastDamage;
            int hurtAt = -100;

            Zombie(double x, double y, double z, int totems) {
                this.x = x;
                this.y = y;
                this.z = z;
                this.totems = totems;
            }

            @Override
            public boolean valid() {
                return hp > 0;
            }

            @Override
            public double x() {
                return x;
            }

            @Override
            public double y() {
                return y;
            }

            @Override
            public double z() {
                return z;
            }

            @Override
            public Object key() {
                return id;
            }

            @Override
            public Outcome hit() {
                hitsThisTick++;
                if (firstHitTick < 0) firstHitTick = now;
                Integer last = lastHit.put(id, now);
                if (last != null) minGap = Math.min(minGap, now - last);
                double dmg = 1000;
                if (20 - (now - hurtAt) > 10 && dmg <= lastDamage) return Outcome.BLOCKED; // vanilla cooldown
                hurtAt = now;
                lastDamage = dmg;
                if (dmg >= hp) {
                    if (totems > 0) {
                        totems--;
                        hp = 1;
                        lastDamage = Float.MAX_VALUE; // TotemLockout
                        return Outcome.SURVIVED;
                    }
                    hp = 0;
                    return Outcome.DEATH;
                }
                hp -= dmg;
                return Outcome.SURVIVED;
            }
        }
    }
}
