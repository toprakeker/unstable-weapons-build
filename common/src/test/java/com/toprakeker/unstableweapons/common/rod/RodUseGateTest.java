package com.toprakeker.unstableweapons.common.rod;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** One click = one rod action, whatever the client repeats while the use button is held. */
class RodUseGateTest {

    /** The Unstable rod as RodHandler + UnstableRodMode drive it: a use casts, the next one fires. */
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
            if (broken || !gate.accept(id, tick, ms, mspt)) return;
            if (!armed) {
                armed = true;
                casts++;
                return;
            }
            armed = false;
            strikes.add(tick);
            if (!infinite && --usesLeft <= 0) broken = true;
        }

        /** The use button held from {@code from} for {@code ticks} ticks: vanilla sends a use every 4 ticks. */
        void hold(long from, int ticks, double mspt) {
            for (long t = from; t < from + ticks; t += 4) use(t, Math.round(t * mspt), mspt);
        }
    }

    @Test
    void theLiveIncidentWithoutTheGateIsAStrikeEveryEightTicks() {
        // what the server did: an infinite rod, button held for a second = cast, fire, cast, fire, cast, fire
        boolean armed = false;
        List<Integer> strikes = new ArrayList<>();
        for (int t = 0; t < 24; t += 4) {
            if (armed) strikes.add(t);
            armed = !armed;
        }
        assertEquals(List.of(4, 12, 20), strikes, "three strikes within one second (20:38:36 in the server log)");
    }

    @Test
    void holdingTheButtonIsOneAction() {
        Rod rod = new Rod("r", 1, true);
        rod.hold(100, 40, 50);
        assertEquals(1, rod.casts, "the held button casts once");
        assertEquals(List.of(), rod.strikes, "and never fires");
        rod.use(160, 8000, 50); // a new click
        assertEquals(List.of(160L), rod.strikes);
    }

    @Test
    void oneReelIsOneStrike() {
        Rod rod = new Rod("r", 1, true);
        rod.use(0, 0, 50); // cast
        rod.hold(60, 200, 50); // reel, and keep the button down for 10 s
        assertEquals(List.of(60L), rod.strikes, "exactly one strike per reel");
        assertEquals(1, rod.casts, "and no new cast from the same held button");
        assertFalse(rod.armed);
    }

    @Test
    void aRodWithSeveralUsesFiresOncePerClick() {
        Rod rod = new Rod("r", 3, false);
        long t = 0;
        for (int click = 0; click < 6; click++, t += 40) rod.hold(t, 20, 50);
        assertEquals(3, rod.strikes.size());
        assertEquals(List.of(40L, 120L, 200L), rod.strikes);
        assertTrue(rod.broken);
    }

    @Test
    void separateClicksPass() {
        RodUseGate g = new RodUseGate();
        assertTrue(g.accept("r", 0, 0, 50));
        assertTrue(g.accept("r", 7, 350, 50), "a second click 0.35 s later");
        assertTrue(g.accept("r", 20, 1000, 50));
        assertFalse(g.accept("r", 24, 1200, 50), "the repeat of a held button, 4 ticks later");
        assertFalse(g.accept("r", 28, 1400, 50), "a swallowed repeat still counts as the latest use");
        assertFalse(g.accept("r", 32, 1600, 50));
        assertTrue(g.accept("r", 40, 2000, 50), "released, clicked again");
    }

    @Test
    void rodsDoNotBlockEachOther() {
        RodUseGate g = new RodUseGate();
        assertTrue(g.accept("a", 10, 500, 50));
        assertTrue(g.accept("b", 10, 500, 50), "another rod in the same tick (several armed rods)");
        assertTrue(g.accept("c", 11, 550, 50));
        assertFalse(g.accept("a", 12, 600, 50));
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
        rod.use(0, 0, 200);
        rod.hold(50, 80, 200);
        assertEquals(1, rod.strikes.size());
        assertEquals(1, rod.casts);
        RodUseGate g = new RodUseGate();
        assertTrue(g.accept("r", 0, 0, 200));
        assertTrue(g.accept("r", 8, 1600, 200), "8 ticks later is a new click at any tick rate");
    }

    @Test
    void aClickDuringALagTickPassesWhenTheArrivalIsKnown() {
        // CI (Fabric): reel at tick 100 fires a 484-TNT stab, tick 101 takes 4.5 s; the next cast arrived 1.2 s after
        // the reel and was handled right after the lag tick (dt = 1). Handling time alone calls it a repeat.
        RodUseGate g = new RodUseGate();
        assertTrue(g.accept("r", 100, 10_000, 10_000, 50));
        assertTrue(g.accept("r", 101, 14_600, 11_200, 50), "a deliberate click made during the lag tick");
        RodUseGate blind = new RodUseGate();
        assertTrue(blind.accept("r", 100, 10_000, 50));
        assertFalse(blind.accept("r", 101, 14_600, 50), "without the arrival the fallback swallows it");
    }

    @Test
    void repeatsQueuedDuringALagTickAreSwallowedByTheirArrival() {
        // the button stays down after the reel: repeats arrive every 200 ms while tick 101 takes 4 s, then all are
        // handled in one burst; the first of the burst is 4 s after the reel in handling time but 200 ms in arrival
        RodUseGate g = new RodUseGate();
        assertTrue(g.accept("r", 100, 10_000, 10_000, 50), "the reel");
        for (int k = 1; k <= 20; k++) {
            assertFalse(g.accept("r", 101, 14_050 + k, 10_000 + 200L * k, 50), "queued repeat " + k);
        }
        assertFalse(g.accept("r", 105, 14_300, 14_200, 50), "still held after the burst");
        assertTrue(g.accept("r", 120, 15_200, 15_100, 50), "released, clicked again");
    }

    @Test
    void arrivalWindowFollowsTheTickRate() {
        RodUseGate g = new RodUseGate();
        assertTrue(g.accept("r", 0, 0, 0, 200));
        assertFalse(g.accept("r", 4, 800, 800, 200), "a held repeat at /tick rate 5 (4 ticks = 800 ms)");
        assertTrue(g.accept("r", 20, 4000, 4000, 200));
    }

    @Test
    void oldEntriesAreDropped() {
        RodUseGate g = new RodUseGate();
        for (int i = 0; i < 2000; i++) assertTrue(g.accept("rod" + i, i * 10L, i * 500L, 50));
        assertTrue(g.size() <= 257, "size " + g.size());
        assertTrue(g.accept("rod0", 30_000, 1_500_000, 50));
    }
}
