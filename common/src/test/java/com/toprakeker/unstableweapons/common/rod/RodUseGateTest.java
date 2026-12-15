package com.toprakeker.unstableweapons.common.rod;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

/**
 * Rod clicks behave like Tovek Orbital Strike 1.0.4 (RodHandler: no gate; first use casts, any next use reels and
 * breaks the rod, the strike lands) and Orbital Wither Cannon 1.0.8 (no gate; a use with the bobber out fires and
 * breaks the rod). The only guard left is for rods that survive their shot (infinite / uses left).
 */
class RodUseGateTest {

    /** Tovek Orbital Strike 1.0.4 / Wither Cannon 1.0.8: every use reaches the rod; cast, then fire + break. */
    private static final class Tos {
        boolean cast, broken;
        final List<Long> strikes = new ArrayList<>();
        int casts;

        void use(long tick) {
            if (broken) return;
            if (!cast) {
                cast = true;
                casts++;
                return;
            }
            strikes.add(tick);
            broken = true;
        }
    }

    /** The UW rod as RodHandler + UnstableRodMode drive it: a use casts, the next one fires and spends a use. */
    private static final class Rod {
        final RodUseGate gate = new RodUseGate();
        final String id;
        final boolean infinite;
        int usesLeft;
        boolean armed, broken;
        final List<Long> strikes = new ArrayList<>();
        int casts;

        Rod(String id, int uses, boolean infinite) {
            this.id = id;
            this.usesLeft = uses;
            this.infinite = infinite;
        }

        void use(long tick, long ms, double mspt) {
            use(tick, ms, RodUseGate.UNKNOWN, mspt);
        }

        void use(long tick, long ms, long arrival, double mspt) {
            if (broken || !gate.accept(id, tick, ms, arrival, mspt)) return;
            if (!armed) {
                armed = true;
                casts++;
                return;
            }
            armed = false;
            strikes.add(tick);
            if (!infinite && --usesLeft <= 0) broken = true;
            else gate.fired(id); // the rod is still there: the rest of a held press must not cast it again
        }

        /** The use button held from {@code from} for {@code ticks} ticks: vanilla sends a use every 4 ticks. */
        void hold(long from, int ticks, double mspt) {
            for (long t = from; t < from + ticks; t += 4) use(t, Math.round(t * mspt), Math.round(t * mspt), mspt);
        }
    }

    @Test
    void theLiveIncidentWithoutAnyGuardIsAStrikeEveryEightTicks() {
        // an infinite rod, button held for a second = cast, fire, cast, fire, cast, fire (why the guard exists)
        boolean armed = false;
        List<Integer> strikes = new ArrayList<>();
        for (int t = 0; t < 24; t += 4) {
            if (armed) strikes.add(t);
            armed = !armed;
        }
        assertEquals(List.of(4, 12, 20), strikes, "three strikes within one second (20:38:36 in the server log)");
    }

    @Test
    void aFastDoubleClickFiresLikeTos() {
        // cast, then reel 0 (same tick), 50, 100, 150, 250 ms later: TOS reels, fires and breaks the rod every time
        for (long gapMs : new long[] {0, 50, 100, 150, 250}) {
            long gapTicks = gapMs / 50;
            Tos tos = new Tos();
            tos.use(100);
            tos.use(100 + gapTicks);
            for (boolean arrivalKnown : new boolean[] {true, false}) {
                Rod rod = new Rod("r", 1, false);
                long a1 = arrivalKnown ? 5000 : RodUseGate.UNKNOWN, a2 = arrivalKnown ? 5000 + gapMs : RodUseGate.UNKNOWN;
                rod.use(100, 5000, a1, 50);
                rod.use(100 + gapTicks, 5000 + gapMs, a2, 50);
                String what = gapMs + " ms, arrival " + (arrivalKnown ? "known" : "unknown");
                assertEquals(tos.casts, rod.casts, what);
                assertEquals(tos.strikes, rod.strikes, "the reel fires: " + what);
                assertTrue(rod.broken, "and the single-use rod is gone: " + what);
            }
        }
    }

    @Test
    void aFastDoubleClickOnAnInfiniteRodFiresToo() {
        Rod rod = new Rod("r", 1, true);
        rod.use(10, 500, 500, 50);
        rod.use(12, 600, 600, 50); // 100 ms later
        assertEquals(List.of(12L), rod.strikes);
        assertFalse(rod.armed);
    }

    @Test
    void holdingTheButtonOnASingleUseRodIsCastThenFireLikeTos() {
        // TOS: the cast, then the first repeat 4 ticks later reels: the rod breaks, the strike lands
        Tos tos = new Tos();
        for (long t = 100; t < 160; t += 4) tos.use(t);
        Rod rod = new Rod("r", 1, false);
        rod.hold(100, 60, 50);
        assertEquals(1, tos.casts);
        assertEquals(List.of(104L), tos.strikes);
        assertEquals(tos.casts, rod.casts);
        assertEquals(tos.strikes, rod.strikes);
        assertTrue(rod.broken);
    }

    @Test
    void holdingTheButtonOnAnInfiniteRodIsCastThenOneStrike() {
        Rod rod = new Rod("r", 1, true);
        rod.hold(100, 200, 50); // 10 s held
        assertEquals(1, rod.casts, "cast once");
        assertEquals(List.of(104L), rod.strikes, "fire once, never cast + fire again while held");
        assertFalse(rod.armed, "no bobber left out");
        rod.use(400, 20_000, 20_000, 50); // released, clicked again
        assertEquals(2, rod.casts);
        rod.use(402, 20_100, 20_100, 50); // and a fast second click fires
        assertEquals(List.of(104L, 402L), rod.strikes);
    }

    @Test
    void holdingTheButtonOnAnArmedInfiniteRodIsOneStrike() {
        Rod rod = new Rod("r", 1, true);
        rod.use(0, 0, 0, 50); // cast
        rod.hold(60, 200, 50); // reel, and keep the button down for 10 s
        assertEquals(List.of(60L), rod.strikes, "exactly one strike");
        assertEquals(1, rod.casts, "and no new cast from the same held button");
        assertFalse(rod.armed);
    }

    @Test
    void jitteredHeldRepeatsAreStillSwallowed() {
        // repeats leave the client every 200 ms; the network moves each arrival by up to +-45 ms
        SplittableRandom rng = new SplittableRandom(7);
        for (int run = 0; run < 200; run++) {
            Rod rod = new Rod("r" + run, 1, true);
            long base = 10_000;
            for (int k = 0; k < 30; k++) {
                long sent = base + 200L * k;
                long arrival = sent + 60 + rng.nextLong(-45, 46);
                long tick = arrival / 50; // handled on the next tick boundary
                rod.use(tick, tick * 50, arrival, 50);
            }
            assertEquals(1, rod.casts, "run " + run);
            assertEquals(1, rod.strikes.size(), "run " + run);
        }
    }

    @Test
    void aRodWithSeveralUsesFiresOncePerPress() {
        // each press is held for a second: cast + fire, like a single-use rod, then the rest of the press is ignored
        Rod rod = new Rod("r", 3, false);
        for (long t = 0; t < 240; t += 40) rod.hold(t, 20, 50);
        assertEquals(List.of(4L, 44L, 84L), rod.strikes);
        assertTrue(rod.broken);
        assertEquals(3, rod.casts);
    }

    @Test
    void separateClicksPass() {
        RodUseGate g = new RodUseGate();
        assertTrue(g.accept("r", 0, 0, 50), "cast");
        assertTrue(g.accept("r", 2, 100, 50), "reel 100 ms later");
        g.fired("r");
        assertFalse(g.accept("r", 6, 300, 50), "the held repeat after the shot");
        assertFalse(g.accept("r", 10, 500, 50), "a swallowed repeat still counts as the latest use");
        assertTrue(g.accept("r", 20, 1000, 50), "released, clicked again");
        assertTrue(g.accept("r", 24, 1200, 50), "no shot since: the next use passes at any speed");
        assertTrue(g.accept("r", 25, 1250, 50));
    }

    @Test
    void rodsDoNotBlockEachOther() {
        RodUseGate g = new RodUseGate();
        assertTrue(g.accept("a", 10, 500, 50));
        g.fired("a");
        assertTrue(g.accept("b", 10, 500, 50), "another rod in the same tick (several armed rods)");
        assertTrue(g.accept("c", 11, 550, 50));
        assertFalse(g.accept("a", 12, 600, 50));
        assertTrue(g.accept("b", 12, 600, 50));
    }

    @Test
    void aLaggingServerDoesNotLetRepeatsThrough() {
        // 1 TPS: the client still repeats every 0.2 s; the server handles five queued uses per tick, one second apart
        Rod rod = new Rod("r", 1, true);
        rod.use(0, 0, 50); // cast
        for (long tick = 100; tick < 110; tick++) {
            for (int k = 0; k < 5; k++) rod.use(tick, 5000 + (tick - 100) * 1000 + k, 50);
        }
        assertEquals(1, rod.strikes.size(), "one strike although each burst starts a second after the last");
        assertEquals(1, rod.casts);
        // ticks of 250 ms: one repeat per tick
        Rod slow = new Rod("s", 1, true);
        slow.use(0, 0, 50);
        for (long tick = 100; tick < 140; tick++) slow.use(tick, 5000 + (tick - 100) * 250, 50);
        assertEquals(1, slow.strikes.size());
        assertEquals(1, slow.casts);
    }

    @Test
    void slowMotionTickRatesScaleTheWindow() {
        // /tick rate 5: client ticks are 200 ms, a held button repeats every 800 ms
        Rod rod = new Rod("r", 1, true);
        rod.use(0, 0, 0, 200);
        rod.hold(50, 80, 200);
        assertEquals(1, rod.strikes.size());
        assertEquals(1, rod.casts);
        RodUseGate g = new RodUseGate();
        assertTrue(g.accept("r", 0, 0, 0, 200));
        g.fired("r");
        assertFalse(g.accept("r", 4, 800, 800, 200), "a held repeat at /tick rate 5 (4 ticks = 800 ms)");
        RodUseGate h = new RodUseGate();
        assertTrue(h.accept("r", 0, 0, 0, 200));
        h.fired("r");
        assertTrue(h.accept("r", 8, 1600, 1600, 200), "8 ticks later is a new click at any tick rate");
    }

    @Test
    void aClickDuringALagTickPassesWhenTheArrivalIsKnown() {
        // CI (Fabric): an infinite rod's reel at tick 100 fires a 484-TNT stab, tick 101 takes 4.5 s; the next cast
        // arrived 1.2 s after the reel and was handled right after the lag tick (dt = 1)
        RodUseGate g = new RodUseGate();
        assertTrue(g.accept("r", 100, 10_000, 10_000, 50));
        g.fired("r");
        assertTrue(g.accept("r", 101, 14_600, 11_200, 50), "a deliberate click made during the lag tick");
        RodUseGate blind = new RodUseGate();
        assertTrue(blind.accept("r", 100, 10_000, 50));
        blind.fired("r");
        assertFalse(blind.accept("r", 101, 14_600, 50), "without the arrival the fallback swallows it");
    }

    @Test
    void repeatsQueuedDuringALagTickAreSwallowedByTheirArrival() {
        // the button stays down after the reel: repeats arrive every 200 ms while tick 101 takes 4 s, then all are
        // handled in one burst; the first of the burst is 4 s after the reel in handling time but 200 ms in arrival
        RodUseGate g = new RodUseGate();
        assertTrue(g.accept("r", 100, 10_000, 10_000, 50), "the reel");
        g.fired("r");
        for (int k = 1; k <= 20; k++) {
            assertFalse(g.accept("r", 101, 14_050 + k, 10_000 + 200L * k, 50), "queued repeat " + k);
        }
        assertFalse(g.accept("r", 105, 14_300, 14_200, 50), "still held after the burst");
        assertTrue(g.accept("r", 120, 15_200, 15_100, 50), "released, clicked again");
    }

    @Test
    void aCastIsNeverSwallowedByTheReelBeforeIt() {
        // a reel that did not fire (no gate.fired: the rod broke, or nothing was armed) never blocks the next use
        RodUseGate g = new RodUseGate();
        for (int k = 0; k < 10; k++) assertTrue(g.accept("r", k, k * 50L, k * 50L, 50), "use " + k);
    }

    @Test
    void oldEntriesAreDropped() {
        RodUseGate g = new RodUseGate();
        for (int i = 0; i < 2000; i++) {
            assertTrue(g.accept("rod" + i, i * 10L, i * 500L, 50));
            g.fired("rod" + i);
        }
        assertTrue(g.size() <= 257, "size " + g.size());
        assertTrue(g.accept("rod0", 30_000, 1_500_000, 50));
    }
}
