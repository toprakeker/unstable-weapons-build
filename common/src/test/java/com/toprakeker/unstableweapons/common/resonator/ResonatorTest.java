package com.toprakeker.unstableweapons.common.resonator;

import static org.junit.jupiter.api.Assertions.*;

import com.toprakeker.unstableweapons.common.HelpText;
import com.toprakeker.unstableweapons.common.config.ArsenalConfig;
import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.menu.MenuWeapons;
import com.toprakeker.unstableweapons.common.menu.SettingLabels;
import com.toprakeker.unstableweapons.common.resonator.ResonatorHost.Kind;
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
        for (String gone : List.of("affectPlayers", "affectMobs", "excludeTeam")) {
            assertNull(s.get(gone), gone + ": no target selection any more, everyone under the circle is hit");
        }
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
        Settings paperItem = base.withOverrides(Map.of("pulseinterval", "20", "maxhitspertick", "5", "radius", "20", "pulses", "4"));
        assertEquals(20, paperItem.getInt("pulseInterval"));
        assertEquals(5, paperItem.getInt("maxHitsPerTick"));
        assertEquals(20, ResonatorSettings.params(paperItem, false).radius());
        assertEquals(4, ResonatorSettings.params(paperItem, false).pulses());
        // rods given before the rule change may still carry excludeteam=false: ignored, the rod still works
        Settings oldRod = base.withOverrides(Map.of("excludeteam", "false", "radius", "12"));
        assertEquals(12, oldRod.getInt("radius"));
    }

    @Test
    void everyoneUnderTheRingNobodyAboveIt() {
        assertTrue(ResonatorRules.underCircle(36.5, 0.5, 0.5, 0.5, 36), "exactly on the edge");
        assertFalse(ResonatorRules.underCircle(37.0, 0.5, 0.5, 0.5, 36), "just outside");
        assertEquals(5.0, ResonatorRules.horizontalDistance(3.5, 4.5, 0.5, 0.5), 1e-9);
        assertTrue(ResonatorRules.COLUMN_MIN_Y <= -20_000_000, "down to the bottom of the world and below");
        // the ring: 19 above the target block's top face; feet strictly below it are hit
        assertEquals(76.0, ResonatorRules.ringY(57), 1e-9);
        assertTrue(ResonatorRules.belowRing(75.99, 76), "just below the ring");
        assertFalse(ResonatorRules.belowRing(76, 76), "standing on the ring's plane is safe");
        assertFalse(ResonatorRules.belowRing(77, 76), "1 block above the ring is safe");
        assertTrue(ResonatorRules.belowRing(-63, 76), "120 below the centre");
        assertTrue(ResonatorRules.hits(10.5, 60, 0.5, 0.5, 0.5, 36, 76));
        assertFalse(ResonatorRules.hits(10.5, 80, 0.5, 0.5, 0.5, 36, 76), "inside the circle but above the ring");
        assertFalse(ResonatorRules.hits(40.5, 60, 0.5, 0.5, 0.5, 36, 76), "below the ring but outside the circle");
        // the shooter and its team are hit; they just get no attacker (vanilla friendly fire / pvp would spare them)
        assertFalse(ResonatorRules.blameShooter(true, true, false), "the shooter hits itself without an attacker");
        assertFalse(ResonatorRules.blameShooter(false, true, false), "a mob shooter too");
        assertFalse(ResonatorRules.blameShooter(true, false, true), "teammate players: no attacker, so friendlyFire false can't spare them");
        assertTrue(ResonatorRules.blameShooter(false, false, true), "team mobs: vanilla has no friendly fire check, keep the attacker");
        assertTrue(ResonatorRules.blameShooter(true, false, false), "everyone else: the shooter is the attacker");
    }

    @Test
    void theShooterInsideTheArmyDiesWithIt() {
        Sim sim = new Sim(TestArmy.layout(1000, 1.5));
        Sim.Zombie shooter = sim.add(0.5, 58, 0.5, 0); // stands in the middle of the army, no totem
        ResonatorSequence seq = sim.run(params(4, 40, 60));
        assertEquals(0, shooter.hp, "the shooter is hit like everyone else");
        assertArrayEquals(new int[] {223, 264, 263, 250}, TestArmy.perClass(TestArmy.layout(1000, 1.5)), "army split unchanged");
        assertArrayEquals(new int[] {224, 264, 263, 250}, seq.deathsPerPulse(), "the army's 223/264/263/250 + the shooter in pulse 1");
        assertArrayEquals(new int[] {1001, 777, 513, 250}, seq.targetsPerPulse());
        assertEquals(0, sim.alive());
    }

    @Test
    void onlyTargetsBelowTheRingAreHit() {
        double ring = ResonatorRules.ringY(57); // 76: the strike centre's top face is y 57
        Sim sim = new Sim(List.of());
        Sim.Zombie above = sim.add(0.5, ring + 1, 0.5, 0);           // 1 block above the ring: safe
        Sim.Zombie on = sim.add(1.5, ring, 0.5, 0);                  // feet on the ring's plane: safe
        Sim.Zombie justBelow = sim.add(2.5, ring - 0.1, 0.5, 0);     // just below the ring: hit
        Sim.Zombie high = sim.add(-2.5, 57 + 120, 0.5, 0);           // 120 blocks above the centre: safe
        Sim.Zombie sky = sim.add(10.5, 2000, 0.5, 0);                // far above the build limit (elytra): safe
        Sim.Zombie deep = sim.add(-10.5, 57 - 120, 0.5, 0);          // 120 blocks below the centre: hit
        Sim.Zombie void_ = sim.add(-12.5, -200, 0.5, 0);             // below the world bottom: hit
        Sim.Zombie edge = sim.add(0.5 + 35.9, ring - 1, 0.5, 0);     // just inside, flying under the ring: hit
        Sim.Zombie outHigh = sim.add(0.5 + 36.2, ring - 1, 0.5, 0);  // just outside, under the ring height: safe
        Sim.Zombie outLow = sim.add(0.5, 57, 0.5 - 36.2, 0);         // just outside, on the ground: safe
        Sim.Zombie team = sim.add(3.5, 57, 0.5, 0);                  // the shooter's teammate: no special case
        ResonatorSequence seq = sim.run(params(1, 40, 60));
        assertEquals(ring, seq.ringY(), 1e-9, "the rule's ring is the sequence's ring");
        assertEquals(20, above.hp, "1 block above the ring is safe");
        assertEquals(20, on.hp, "standing on the ring's plane is safe");
        assertEquals(0, justBelow.hp, "just below the ring is hit");
        assertEquals(20, high.hp, "120 blocks above the centre is above the ring: safe");
        assertEquals(20, sky.hp);
        assertEquals(0, deep.hp, "120 blocks below the centre is hit");
        assertEquals(0, void_.hp);
        assertEquals(0, edge.hp);
        assertEquals(0, team.hp, "teammates are hit");
        assertEquals(20, outHigh.hp, "outside the radius is safe");
        assertEquals(20, outLow.hp);
        assertArrayEquals(new int[] {5}, seq.targetsPerPulse());
    }

    @Test
    void theShooterAboveTheRingIsSafeBelowItDies() {
        double ring = ResonatorRules.ringY(57);
        Sim sim = new Sim(TestArmy.layout(1000, 1.5));
        Sim.Zombie shooterAbove = sim.add(0.5, ring + 1, 0.5, 1);    // the shooter on a pillar above the ring, 1 totem
        Sim.Zombie mateUnder = sim.add(4.5, ring - 4, 0.5, 1);       // a teammate flying under the ring, 1 totem
        ResonatorSequence seq = sim.run(params(4, 40, 60));
        assertEquals(20, shooterAbove.hp, "above the ring: not even a totem pops");
        assertEquals(1, shooterAbove.totems);
        assertEquals(0, mateUnder.hp, "under the ring: hit like the army");
        assertArrayEquals(new int[] {223, 265, 263, 250}, seq.deathsPerPulse(), "the army + the teammate in pulse 2");
        assertArrayEquals(new int[] {1001, 778, 513, 250}, seq.targetsPerPulse());
    }

    @Test
    void climbingAboveTheRingBeforeTheShellArrivesEscapes() {
        double ring = ResonatorRules.ringY(57);
        Sim sim = new Sim(List.of());
        Sim.Zombie climber = sim.add(30.5, 57, 0.5, 0); // the shell reaches 30 blocks ~16 ticks after the dome starts
        Sim.Zombie stays = sim.add(-30.5, 57, 0.5, 0);
        sim.onTick = now -> {
            if (now == ResonatorSequence.DOME0 + 2) climber.y = ring + 0.5; // scanned below, then pearls up
        };
        ResonatorSequence seq = sim.run(params(1, 40, 60));
        assertEquals(20, climber.hp, "above the ring when the shell gets there: safe");
        assertEquals(0, stays.hp);
        assertArrayEquals(new int[] {2}, seq.targetsPerPulse(), "both were below the ring at the scan");
        assertTrue(sim.log.stream().anyMatch(l -> l.contains("deaths 1,") && l.contains("above 1")), sim.log.toString());
    }

    @Test
    void theChargeRingIsDrawnAtTheRuleRingY() {
        Sim sim = new Sim(List.of());
        ResonatorSequence seq = sim.run(params(1, 40, 60));
        assertFalse(sim.cyanRingYs.isEmpty(), "the cyan charge ring was drawn");
        for (double y : sim.cyanRingYs) assertEquals(ResonatorRules.ringY(57), y, 1e-9);
        assertEquals(ResonatorRules.ringY(57), seq.ringY(), 1e-9);
        assertEquals(ResonatorRules.RING_HEIGHT, ResonatorSequence.H);
    }

    @Test
    void theShellReachesTargetsByHorizontalDistanceOnly() {
        Sim sim = new Sim(List.of());
        Sim.Zombie low = sim.add(20.5, 57, 0.5, 0);
        Sim.Zombie high = sim.add(20.5, 57 + 18, 0.5, 0); // just under the ring
        Sim.Zombie near = sim.add(5.5, 57 + 10, 0.5, 0);
        sim.run(params(1, 40, 60));
        assertEquals(sim.hitAt.get(low.id), sim.hitAt.get(high.id), "same ring, same tick, whatever the height");
        assertTrue(sim.hitAt.get(near.id) < sim.hitAt.get(low.id), "the ring reaches the inner target first");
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
        ResonatorSequence seq = sim.run(params(4, 40, 60));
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
        ResonatorSequence seq = sim.run(params(4, 11, 60));
        assertArrayEquals(new int[] {223, 264, 263, 250}, seq.deathsPerPulse());
        assertEquals(0, sim.alive());
        assertEquals(0, seq.totals()[3]);
        assertTrue(sim.minGap >= ResonatorSequence.MIN_GAP, "min gap " + sim.minGap);
    }

    @Test
    void onePulsePopsOneTotem() {
        Sim sim = new Sim(TestArmy.layout(1000, 1.5));
        ResonatorSequence seq = sim.run(params(1, 40, 60));
        assertArrayEquals(new int[] {223}, seq.deathsPerPulse());
        assertEquals(777, sim.alive());
        assertEquals(1, sim.log.stream().filter(l -> l.startsWith("resonator #")).count());
    }

    @Test
    void targetsOutsideTheRadiusAreSafeAndCapRespected() {
        Sim sim = new Sim(TestArmy.layout(400, 3.0)); // 20x20, 57 wide: corners outside radius 20
        ResonatorSequence seq = sim.run(params(1, 40, 7, 20));
        int inside = (int) sim.targets.stream().filter(t -> Math.hypot(t.x - 0.5, t.z - 0.5) <= 20).count();
        assertEquals(inside, seq.targetsPerPulse()[0]);
        assertTrue(sim.maxHitsInOneTick <= 7);
    }

    @Test
    void particlesAndSoundsFollowTheirSettings() {
        Sim off = new Sim(TestArmy.layout(10, 2));
        off.run(new ResonatorSettings.Params(36, 1, 40, 1000, 60, 0.0, 0f));
        assertEquals(0, off.particles);
        assertEquals(0, off.sounds);
        Sim full = new Sim(TestArmy.layout(10, 2));
        full.run(new ResonatorSettings.Params(36, 1, 40, 1000, 60, 1.0, 1f));
        Sim half = new Sim(TestArmy.layout(10, 2));
        half.run(new ResonatorSettings.Params(36, 1, 40, 1000, 60, 0.5, 2f));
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
        assertTrue(t.contains("hits everyone under the ring, including you; above the ring you are safe"), t);
        assertTrue(MenuWeapons.description("resonator").contains("including you"));
        assertTrue(MenuWeapons.description("resonator").contains("above the ring you are safe"));
    }

    // ------------------------------------------------------------------ helpers

    private static ResonatorSettings.Params params(int pulses, int interval, int cap) {
        return params(pulses, interval, cap, 36);
    }

    private static ResonatorSettings.Params params(int pulses, int interval, int cap, double r) {
        return new ResonatorSettings.Params(r, pulses, interval, 1000, cap, 1.0, 1f);
    }

    /** Vanilla damage model of the test army: 20 HP, hurt cooldown 20 (blocks while > 10), totem pop = 1 HP. */
    private static final class Sim implements ResonatorHost {
        final List<Zombie> targets = new ArrayList<>();
        final List<String> log = new ArrayList<>();
        int now, particles, sounds, maxHitsInOneTick, hitsThisTick, firstHitTick = -1, minGap = Integer.MAX_VALUE;
        double maxVolume;
        final Map<UUID, Integer> lastHit = new HashMap<>();
        final Map<UUID, Integer> hitAt = new HashMap<>();
        final List<Double> cyanRingYs = new ArrayList<>();
        java.util.function.IntConsumer onTick = now -> { };

        Sim(List<TestArmy.Member> army) {
            for (TestArmy.Member m : army) targets.add(new Zombie(m.dx() + 0.5, 57, m.dz() + 0.5, m.totems()));
        }

        Zombie add(double x, double y, double z, int totems) {
            Zombie zb = new Zombie(x, y, z, totems);
            targets.add(zb);
            return zb;
        }

        ResonatorSequence run(ResonatorSettings.Params p) {
            ResonatorSequence seq = new ResonatorSequence(this, 0.5, 57, 0.5, p, 1);
            for (now = 0; now < 5000 && !seq.done(); now++) {
                hitsThisTick = 0;
                onTick.accept(now);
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
            if (p.kind() == Kind.DUST && p.rgb() == ResonatorSequence.SCULK_CYAN && now < ResonatorSequence.CHARGE) cyanRingYs.add(y);
        }

        @Override
        public void sound(Sound s, double x, double y, double z, float volume, float pitch) {
            sounds++;
            maxVolume = Math.max(maxVolume, volume);
        }

        @Override
        public List<? extends Target> scan(double cx, double cz, double radius, double ringY) {
            // the platform hosts' rule: under the circle and feet below the ring, nobody spared
            List<Zombie> out = new ArrayList<>();
            for (Zombie t : targets) if (t.hp > 0 && ResonatorRules.hits(t.x, t.y, t.z, cx, cz, radius, ringY)) out.add(t);
            return out;
        }

        @Override
        public void log(String line) {
            log.add(line);
        }

        final class Zombie implements Target {
            final UUID id = UUID.randomUUID();
            final double x, z;
            double y;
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
                hitAt.putIfAbsent(id, now);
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
