package com.toprakeker.unstableweapons.common.resonator;

import com.toprakeker.unstableweapons.common.resonator.ResonatorHost.Kind;
import com.toprakeker.unstableweapons.common.resonator.ResonatorHost.Outcome;
import com.toprakeker.unstableweapons.common.resonator.ResonatorHost.Particle;
import com.toprakeker.unstableweapons.common.resonator.ResonatorHost.Sound;
import com.toprakeker.unstableweapons.common.resonator.ResonatorHost.Target;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * One Sonic Resonator strike, platform independent: the timeline of sonic-proto concept 6 ("Orbital Resonator +
 * Sculk Burst, no shrieker", ResonatorColumn in sonic-proto Effects.java, commit 7c9f082), extended to several pulses.
 *
 * <pre>
 * age 0..23   CHARGE  cyan dust ring 19 blocks above the target ({@link ResonatorRules#ringY}), souls pulled to its centre, accelerating warden
 *                     heartbeat (a ring of sonic booms on every beat), sonic charge sound
 * age 24..31  DROP    the ring fires: a sonic-boom column falls to the ground with a dark/cyan dust + soul trail
 * age 32..46  SHRIEK  impact: block + sculk debris, shriek + warden roar, two mint shriek rings over the heads,
 *                     dark sculk spreading on the ground; the column stands for 6 ticks
 * age 47      PULSE 1 a squashed hemisphere of sonic booms + a ground ring expand at 1.8 blocks/tick; everyone under
 *                     the ring (horizontal distance <= radius, feet below the sky ring, the shooter too; see
 *                     {@link ResonatorRules}) is damaged when the ring's horizontal front reaches it, at most
 *                     maxHitsPerTick per tick (the rest wait in order); above the ring is safe
 * +interval   PULSE k the ring re-fires the column (3 ticks) and another dome expands (pulses setting)
 * </pre>
 * A target is never hit twice within {@link #MIN_GAP} ticks (its hurt cooldown would swallow the hit), so every
 * pulse lands: one totem per pulse at most.
 */
public final class ResonatorSequence {

    public static final int CHARGE = 24, DROP = 8, SHRIEK = 15, LINGER = 8, FADE = 8, STAND = 6, RESTRIKE = 3, HOLD = 4;
    /** Age of the first dome. */
    public static final int DOME0 = CHARGE + DROP + SHRIEK;
    /** Ticks between two hits on the same target (vanilla hurt cooldown is 10). */
    public static final int MIN_GAP = ResonatorSettings.MIN_INTERVAL;
    /** Ring height above the target: the hit rule's {@link ResonatorRules#RING_HEIGHT}, never a copy. */
    public static final double H = ResonatorRules.RING_HEIGHT;
    public static final double DOME_SPEED = 1.8, DOME_H = 0.85;
    public static final int HIT_FX_PER_TICK = 24;

    static final int SCULK_CYAN = 0x29DFEB, SCULK_TEAL = 0x0F7F86, SCULK_DARK = 0x062A31;
    static final int SHRIEK_MINT = 0xC8FFF0, SHRIEK_GREEN = 0x7FF5DA;

    private static final Particle SONIC_BOOM = Particle.of(Kind.SONIC_BOOM);
    private static final Particle SOUL = Particle.of(Kind.SCULK_SOUL);
    private static final Particle POP = Particle.of(Kind.SCULK_CHARGE_POP);
    private static final Particle CHARGE_FX = Particle.of(Kind.SCULK_CHARGE);
    private static final Particle EXPLOSION = Particle.of(Kind.EXPLOSION);
    private static final Particle EMITTER = Particle.of(Kind.EXPLOSION_EMITTER);
    private static final Particle GROUND = Particle.of(Kind.BLOCK_GROUND);
    private static final Particle SCULK_BLOCK = Particle.of(Kind.BLOCK_SCULK);
    private static final Particle PILLAR = Particle.of(Kind.PILLAR_GROUND);
    private static final Particle DUST_CYAN = Particle.dust(SCULK_CYAN, 4.0f);
    private static final Particle DUST_TEAL4 = Particle.dust(SCULK_TEAL, 4.0f);
    private static final Particle DUST_DARK = Particle.dust(SCULK_DARK, 4.0f);
    private static final Particle DUST_TEAL2 = Particle.dust(SCULK_TEAL, 2.0f);
    private static final Particle FADE_MINT = Particle.fade(SHRIEK_MINT, SCULK_DARK, 3.5f);
    private static final Particle FADE_GREEN = Particle.fade(SHRIEK_GREEN, SCULK_DARK, 3.5f);
    private static final Particle FLASH_CYAN = Particle.flash(SCULK_CYAN);
    private static final Particle FLASH_MINT = Particle.flash(SHRIEK_MINT);

    /** One pulse: its dome and its counters. */
    static final class Pulse {
        final int index, start;
        List<? extends Target> pending = new ArrayList<>();
        int domeEnd = -1, outstanding;
        int targets, hits, deaths, survived, blocked, gone, above, firstHit = -1, lastHit = -1;
        boolean scanned, logged;

        Pulse(int index, int start) {
            this.index = index;
            this.start = start;
        }

        boolean finished() {
            return scanned && domeEnd >= 0 && pending.isEmpty() && outstanding == 0;
        }
    }

    record Entry(Target target, Pulse pulse) {
    }

    private final ResonatorHost host;
    private final double cx, cy, cz, r, ringR, sky;
    private final ResonatorSettings.Params p;
    private final int id;
    private final Pulse[] pulses;
    private final LinkedList<Entry> queue = new LinkedList<>();
    private final Map<Object, Integer> lastHitAt = new HashMap<>();
    private final String where;
    private int age, fadeAt = -1;
    private boolean done;
    private double thin;
    // cost of the effect
    private int calls, parts, hitFx;
    private long partsTotal, nanosTotal, nanosMax;
    private int partsMax, callsMax;

    /** @param x y z centre of the target block's top face */
    public ResonatorSequence(ResonatorHost host, double x, double y, double z, ResonatorSettings.Params p, int id) {
        this.host = host;
        this.cx = x;
        this.cy = y;
        this.cz = z;
        this.p = p;
        this.r = p.radius();
        this.id = id;
        this.ringR = Math.max(6, Math.min(12, r * 0.5));
        this.sky = ResonatorRules.ringY(y);
        this.pulses = new Pulse[p.pulses()];
        for (int k = 0; k < pulses.length; k++) pulses[k] = new Pulse(k, DOME0 + k * p.interval());
        this.where = String.format(Locale.ROOT, "%d %d %d", (int) Math.floor(x), (int) Math.floor(y) - 1, (int) Math.floor(z));
    }

    public int id() {
        return id;
    }

    /** The y of the sky ring: drawn there, and only targets with their feet below it are hit. */
    public double ringY() {
        return sky;
    }

    public int age() {
        return age;
    }

    public boolean done() {
        return done;
    }

    /** Dome start tick of pulse k (0-based). */
    public static int pulseStart(int k, int interval) {
        return DOME0 + k * interval;
    }

    /** Upper bound of the strike's length in ticks, as a safety net (the platform drops it after that). */
    public int maxTicks() {
        return DOME0 + (pulses.length - 1) * p.interval() + 600;
    }

    /** One server tick. */
    public void tick() {
        if (done) return;
        calls = 0;
        parts = 0;
        hitFx = 0;
        if (age < CHARGE) {
            charge();
        } else if (age < CHARGE + DROP) {
            drop(age - CHARGE);
        } else if (age < DOME0) {
            shriek(age - CHARGE - DROP);
        }
        for (Pulse pl : pulses) {
            if (pl.index > 0 && age >= pl.start - RESTRIKE && age < pl.start) restrike(age - (pl.start - RESTRIKE));
            if (age >= pl.start) dome(pl, age - pl.start);
        }
        hits();
        boolean all = true;
        for (Pulse pl : pulses) {
            if (pl.finished() && !pl.logged) {
                pl.logged = true;
                host.log(pulseLine(pl));
            }
            all &= pl.logged;
        }
        if (all) {
            if (fadeAt < 0) fadeAt = age + LINGER;
            if (age == fadeAt) p(SOUL, cx, cy + 1.0, cz, 16, 1.6, 0.6, 1.6, 0.04);
            if (age > fadeAt && age < fadeAt + FADE) p(POP, cx, cy + 0.4, cz, 6, 1.8, 0.2, 1.8, 0.02);
            if (age >= fadeAt + FADE) done = true;
        }
        partsTotal += parts;
        partsMax = Math.max(partsMax, parts);
        callsMax = Math.max(callsMax, calls);
        age++;
        if (age > maxTicks()) done = true;
    }

    /** Cost of one tick of this strike, measured by the platform around {@link #tick}. */
    public void account(long nanos) {
        nanosTotal += nanos;
        nanosMax = Math.max(nanosMax, nanos);
    }

    // ------------------------------------------------------------------ phases (sonic-proto ResonatorColumn)

    private void skyRing(double f, double rot) {
        int n = 40;
        for (int i = 0; i < n * f; i++) {
            double a = rot + 2 * Math.PI * i / n;
            double x = cx + Math.cos(a) * ringR, z = cz + Math.sin(a) * ringR;
            p(i % 2 == 0 ? DUST_CYAN : DUST_TEAL4, x, sky, z, 1, 0.05, 0.05, 0.05, 0);
            if (i % 3 == age % 3) p(SOUL, x, sky, z, 1, 0.1, 0.1, 0.1, 0.01);
        }
    }

    private void charge() {
        double rot = age * 0.09;
        skyRing(Math.min(1.0, (age + 1) / 12.0), rot);
        for (int i = 0; i < 12; i++) {
            double a = -rot * 1.7 + 2 * Math.PI * i / 12;
            p(POP, cx + Math.cos(a) * ringR * 0.55, sky, cz + Math.sin(a) * ringR * 0.55, 1, 0, 0, 0, 0);
        }
        // souls are pulled from the ring into its centre
        if (age % 2 == 0) {
            for (int i = 0; i < 8; i++) {
                double a = rot + 2 * Math.PI * i / 8 + age;
                p(SOUL, cx + Math.cos(a) * ringR, sky, cz + Math.sin(a) * ringR, 0, -Math.cos(a), 0.05, -Math.sin(a), 0.42);
            }
        }
        if (age == 3 || age == 10 || age == 16) {
            Particle vib = Particle.vibration((int) Math.floor(cx), (int) Math.floor(sky), (int) Math.floor(cz), 7);
            for (int i = 0; i < 8; i++) {
                double a = rot + i * Math.PI / 4;
                p(vib, cx + Math.cos(a) * ringR, sky, cz + Math.sin(a) * ringR, 1, 0, 0, 0, 0);
            }
        }
        // accelerating heartbeat, the ring pulses with every beat
        if (age == 0 || age == 8 || age == 13 || age == 17 || age == 20 || age == 22) {
            sound(Sound.HEARTBEAT, cx, sky, cz, 8f, 0.8f + age * 0.025f);
            for (int i = 0; i < 10; i++) {
                double a = rot + 2 * Math.PI * i / 10;
                p(SONIC_BOOM, cx + Math.cos(a) * ringR, sky, cz + Math.sin(a) * ringR, 1, 0, 0, 0, 0);
            }
            p(POP, cx, sky, cz, 16, ringR * 0.35, 0.2, ringR * 0.35, 0.02);
        }
        if (age == 10) sound(Sound.SONIC_CHARGE, cx, sky, cz, 8f, 1.0f);
    }

    /** The ring fires a sonic-boom column straight down, with a dark/cyan dust + soul trail. */
    private void drop(int t) {
        double rot = (CHARGE + t) * 0.09;
        if (t == 0) {
            sound(Sound.SONIC_BOOM, cx, sky, cz, 10f, 0.8f);
            sound(Sound.SHRIEK, cx, sky, cz, 6f, 1.3f);
            ring(SONIC_BOOM, ringR * 0.55, sky - 0.5, 2.6, 8, 20, rot, 1, 0);
            ring(SONIC_BOOM, ringR, sky, 3.4, 10, 24, rot, 1, 0);
            p(FLASH_CYAN, cx, sky, cz, 1, 0, 0, 0, 0);
        }
        skyRing(1.0 - (t + 1) / (double) (DROP + 1), rot);
        double f = (t + 1) / (double) DROP;
        double front = Math.max(cy + 0.5, sky - (sky - cy) * Math.pow(f, 1.2));
        column(front, t);
    }

    private void column(double front, int t) {
        for (double y = sky; y >= front - 0.01; y -= 1.3) p(SONIC_BOOM, cx, y, cz, 1, 0, 0, 0, 0);
        p(DUST_CYAN, cx, front + 1, cz, 10, 0.5, 1.5, 0.5, 0);
        // thick dark/cyan trail from the ring down to the front, half the points each tick
        int k = 0;
        for (double q = sky; q > front; q -= 1.0, k++) {
            if ((k + t) % 2 != 0) continue;
            p(k % 2 == 0 ? DUST_DARK : DUST_CYAN, cx, q, cz, 2, 0.7, 0.3, 0.7, 0);
            if (k % 4 == 0) p(SOUL, cx, q, cz, 1, 0.6, 0.3, 0.6, 0.01);
        }
        p(SOUL, cx, front, cz, 8, 1.6, 0.8, 1.6, 0.03);
    }

    private void standingColumn(int t) {
        int k = 0;
        for (double y = sky; y >= cy + 0.49; y -= 1.3, k++) {
            if ((k + t) % 2 != 0) continue;
            p(SONIC_BOOM, cx, y, cz, 1, 0, 0, 0, 0);
        }
    }

    private void shriek(int t) {
        double mouth = cy + 1.2;
        double heads = cy + 2.3; // above the heads of an army: ground-level particles are hidden by the mobs
        if (t < STAND) standingColumn(t);
        if (t == 0) {
            p(GROUND, cx, cy + 0.3, cz, 70, 2.5, 0.4, 2.5, 0.35);
            p(SCULK_BLOCK, cx, cy + 0.5, cz, 50, 2.5, 0.5, 2.5, 0.4);
            p(EXPLOSION, cx, cy + 0.8, cz, 8, 2.2, 0.4, 2.2, 0);
            sound(Sound.SONIC_BOOM, cx, cy, cz, 10f, 0.7f);
            sound(Sound.SHRIEK, cx, cy, cz, 12f, 0.8f);
            sound(Sound.ROAR, cx, cy, cz, 10f, 0.9f);
            sound(Sound.CATALYST_BLOOM, cx, cy, cz, 8f, 0.8f);
            p(FLASH_MINT, cx, mouth, cz, 1, 0, 0, 0, 0);
            for (int d = 0; d < 10; d++) p(Particle.shriek(d * 2), cx, mouth, cz, 1, 0, 0, 0, 0);
            // sound lines: vibrations from the impact out to the edge
            for (int i = 0; i < 20; i++) {
                double a = 2 * Math.PI * i / 20;
                Particle vib = Particle.vibration((int) Math.floor(cx + Math.cos(a) * r * 0.9), (int) Math.floor(heads),
                        (int) Math.floor(cz + Math.sin(a) * r * 0.9), 10);
                p(vib, cx, mouth, cz, 1, 0, 0, 0, 0);
            }
        }
        if (t == 7) sound(Sound.SHRIEK, cx, cy, cz, 10f, 0.65f);
        // two shriek rings race from the impact to the edge above the heads, mint fading to dark sculk
        double rs = Math.min(r, 3.5 + (r - 3.5) * (t + 1) / 11.0);
        for (int k = 0; k < 2; k++) {
            int a = t - k * 6;
            if (a < 0 || a > 8) continue;
            double rr = 3 + (r + 1 - 3) * a / 8.0;
            double y = heads + 0.4 + k * 1.3 + a * 0.12;
            Particle fx = k == 0 ? FADE_MINT : FADE_GREEN;
            int n = Math.max(12, Math.min(72, (int) Math.round(2 * Math.PI * rr / 1.9)));
            for (int i = 0; i < n; i++) {
                double ang = t * 0.21 + k + 2 * Math.PI * i / n;
                p(fx, cx + Math.cos(ang) * rr, y, cz + Math.sin(ang) * rr, 2, 0.35, 0.3, 0.35, 0);
            }
        }
        // the ground darkens: dark sculk dust, sculk charge, souls and sculk crumbs on the same front
        ring(DUST_DARK, Math.max(1.5, rs - 1.2), cy + 0.12, 3.0, 4, 46, t * 0.37, 2, 0.6);
        if (t % 2 == 1) p(DUST_DARK, cx, cy + 0.12, cz, 30, rs * 0.45, 0.02, rs * 0.45, 0);
        ring(CHARGE_FX, rs, cy + 0.15, 2.8, 4, 40, t * 0.5, 1, 0.3);
        if (t % 2 == 0) {
            ring(SOUL, rs, cy + 0.4, 3.0, 6, 36, t * 0.13, 1, 0.2);
            ring(SCULK_BLOCK, rs, cy + 0.2, 4.0, 4, 28, 0.3, 2, 0.4);
        }
        if (t % 3 == 0) sound(Sound.SCULK_SPREAD, cx, cy, cz, 8f, 0.7f + t * 0.02f);
        if (t == SHRIEK - 5) sound(Sound.SONIC_CHARGE, cx, cy, cz, 10f, 1.0f);
        if (t >= SHRIEK - 4) p(POP, cx, mouth, cz, 10, 1.5, 0.6, 1.5, 0.05);
    }

    /** Pulses after the first: the sky ring flashes and fires the column again in {@link #RESTRIKE} ticks. */
    private void restrike(int i) {
        double rot = age * 0.09;
        if (i == 0) {
            sound(Sound.HEARTBEAT, cx, sky, cz, 8f, 1.3f);
            sound(Sound.SONIC_BOOM, cx, sky, cz, 10f, 0.8f);
            ring(SONIC_BOOM, ringR, sky, 3.4, 10, 24, rot, 1, 0);
            p(FLASH_CYAN, cx, sky, cz, 1, 0, 0, 0, 0);
        }
        double front = Math.max(cy + 0.5, sky - (sky - cy) * (i + 1) / (double) RESTRIKE);
        column(front, i);
    }

    private void dome(Pulse pl, int b) {
        if (b == 0) {
            p(EMITTER, cx, cy + 2.0, cz, 1, 0, 0, 0, 0);
            sound(Sound.SONIC_BOOM, cx, cy, cz, 12f, 0.5f);
            sound(Sound.EXPLODE, cx, cy, cz, 8f, 0.6f);
            if (pl.index > 0) {
                p(GROUND, cx, cy + 0.3, cz, 40, 2.5, 0.4, 2.5, 0.35);
                p(SCULK_BLOCK, cx, cy + 0.5, cz, 30, 2.5, 0.5, 2.5, 0.4);
                sound(Sound.SHRIEK, cx, cy, cz, 10f, 0.8f);
            }
            pl.pending = new ArrayList<>(host.scan(cx, cz, r, sky));
            pl.targets = pl.pending.size();
            pl.scanned = true;
        }
        if (pl.index > 0 && b < 3) standingColumn(b);
        double rb = 2.0 + b * DOME_SPEED;
        double full = 2.0 + Math.floor((r + 3 - 2.0) / DOME_SPEED) * DOME_SPEED;
        if (pl.domeEnd >= 0 && b - pl.domeEnd < HOLD) drawDome(full, b);
        if (pl.domeEnd < 0) {
            drawDome(rb, b);
            boolean last = rb > r + 3;
            for (Iterator<? extends Target> it = pl.pending.iterator(); it.hasNext(); ) {
                Target e = it.next();
                if (!e.valid()) {
                    it.remove();
                    pl.gone++;
                    continue;
                }
                if (!ResonatorRules.belowRing(e.y(), sky)) { // climbed above the ring since the scan: safe
                    it.remove();
                    pl.above++;
                    continue;
                }
                if (last || ResonatorRules.horizontalDistance(e.x(), e.z(), cx, cz) <= rb) {
                    it.remove();
                    queue.add(new Entry(e, pl));
                    pl.outstanding++;
                }
            }
            if (last) pl.domeEnd = b;
        }
    }

    /** The squashed hemisphere of sonic booms: ground ring every tick, the shell every other tick. */
    private void drawDome(double rad, int b) {
        if (rad > r + 3) return;
        double[] lat = b % 2 == 0 ? new double[] {0, 15, 30, 45, 60, 75, 90} : new double[] {0};
        for (int k = 0; k < lat.length; k++) {
            double phi = Math.toRadians(lat[k]);
            double rr = rad * Math.cos(phi), y = cy + 0.9 + rad * DOME_H * Math.sin(phi);
            if (lat[k] == 90) {
                p(SONIC_BOOM, cx, y, cz, 1, 0, 0, 0, 0);
                continue;
            }
            ring(SONIC_BOOM, rr, y, Math.max(k == 0 ? 3.0 : 2.8, rad / 8), 3, 60, b * 0.2 + k * 0.5, 1, 0);
        }
        if (b % 2 == 0) ring(PILLAR, rad, cy + 0.1, 4.5, 4, 32, 0.4, 2, 0.2);
        ring(DUST_TEAL2, Math.max(0.5, rad - 1.5), cy + 0.3, 3.0, 4, 50, 0.1, 1, 0.2);
    }

    /** Damage in the order the shells reached the targets, at most maxHitsPerTick per tick. */
    private void hits() {
        int n = 0;
        for (Iterator<Entry> it = queue.iterator(); it.hasNext() && n < p.maxHitsPerTick(); ) {
            Entry e = it.next();
            Target t = e.target();
            Pulse pl = e.pulse();
            if (!t.valid()) {
                it.remove();
                pl.outstanding--;
                pl.gone++;
                continue;
            }
            if (!ResonatorRules.belowRing(t.y(), sky)) { // climbed above the ring while waiting: safe
                it.remove();
                pl.outstanding--;
                pl.above++;
                continue;
            }
            Integer last = lastHitAt.get(t.key());
            if (last != null && age - last < MIN_GAP) continue; // still in its hurt cooldown: wait
            it.remove();
            pl.outstanding--;
            Outcome o = t.hit();
            n++;
            lastHitAt.put(t.key(), age);
            pl.hits++;
            switch (o) {
                case DEATH -> pl.deaths++;
                case SURVIVED -> pl.survived++;
                case BLOCKED -> pl.blocked++;
            }
            if (pl.firstHit < 0) pl.firstHit = age;
            pl.lastHit = age;
            if (hitFx < HIT_FX_PER_TICK) {
                hitFx++;
                p(SOUL, t.x(), t.y() + 1.2, t.z(), 2, 0.25, 0.4, 0.25, 0.04);
            }
        }
    }

    // ------------------------------------------------------------------ output helpers

    private void ring(Particle pe, double rad, double y, double spacing, int min, int max, double phase, int count, double spread) {
        int n = (int) Math.round(2 * Math.PI * rad / spacing);
        n = Math.max(min, Math.min(max, n));
        for (int i = 0; i < n; i++) {
            double a = phase + 2 * Math.PI * i / n;
            p(pe, cx + Math.cos(a) * rad, y, cz + Math.sin(a) * rad, count, spread, spread, spread, 0);
        }
    }

    /**
     * Emits a particle call, scaled by the particle factor: bursts (4+) get fewer particles, single particles are
     * thinned evenly (every 1/f-th call).
     */
    private void p(Particle pe, double x, double y, double z, int n, double dx, double dy, double dz, double speed) {
        double f = p.particleFactor();
        if (f <= 0) return;
        int count = n;
        if (f < 1) {
            if (n >= 4) {
                count = Math.max(1, (int) Math.round(n * f));
            } else {
                thin += f;
                if (thin < 1) return;
                thin -= 1;
            }
        }
        host.particle(pe, x, y, z, count, dx, dy, dz, speed);
        calls++;
        parts += Math.max(1, count);
    }

    private void sound(Sound s, double x, double y, double z, float vol, float pitch) {
        if (p.volume() <= 0) return;
        host.sound(s, x, y, z, vol * p.volume(), pitch);
    }

    // ------------------------------------------------------------------ results

    private String pulseLine(Pulse pl) {
        return String.format(Locale.ROOT,
                "resonator #%d pulse %d/%d at %s: targets %d, hits %d, deaths %d, survived %d, blocked %d, gone %d, above %d (hits from tick %d to %d)",
                id, pl.index + 1, pulses.length, where, pl.targets, pl.hits, pl.deaths, pl.survived, pl.blocked, pl.gone, pl.above,
                pl.firstHit, pl.lastHit);
    }

    /** Totals over all pulses: hits, deaths, survived, blocked. */
    public int[] totals() {
        int[] t = new int[4];
        for (Pulse pl : pulses) {
            t[0] += pl.hits;
            t[1] += pl.deaths;
            t[2] += pl.survived;
            t[3] += pl.blocked;
        }
        return t;
    }

    /** Deaths per pulse (index = pulse). */
    public int[] deathsPerPulse() {
        int[] d = new int[pulses.length];
        for (int k = 0; k < pulses.length; k++) d[k] = pulses[k].deaths;
        return d;
    }

    /** Targets per pulse (scanned at each dome start). */
    public int[] targetsPerPulse() {
        int[] d = new int[pulses.length];
        for (int k = 0; k < pulses.length; k++) d[k] = pulses[k].targets;
        return d;
    }

    public int particlesMaxPerTick() {
        return partsMax;
    }

    /** "strike done" details. */
    public String summary() {
        int[] t = totals();
        int ticks = Math.max(1, age);
        return String.format(Locale.ROOT,
                "pulses %d, radius %.0f, hits %d, deaths %d, survived %d, blocked %d, %d ticks, particles avg %.1f max %d /tick,"
                        + " calls max %d /tick, own cost avg %.2f max %.2f ms/tick",
                pulses.length, r, t[0], t[1], t[2], t[3], age, partsTotal / (double) ticks, partsMax, callsMax,
                nanosTotal / (double) ticks / 1e6, nanosMax / 1e6);
    }
}
