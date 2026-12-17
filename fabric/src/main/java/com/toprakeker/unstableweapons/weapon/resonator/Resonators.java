package com.toprakeker.unstableweapons.weapon.resonator;

import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.resonator.ResonatorSequence;
import com.toprakeker.unstableweapons.common.resonator.ResonatorSettings;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import com.toprakeker.unstableweapons.weapon.extra.WeaponSupport;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.world.ServerWorld;

/**
 * Running Sonic Resonator strikes, ticked at the end of every server tick. Nothing is spawned in the world (only
 * particles, sounds and damage), so a server stop simply drops them. Each strike logs one line per pulse and a
 * {@code strike done resonator ...} line with its cost and the server's tick times while it ran.
 */
public final class Resonators {

    private static final class Active {
        final ResonatorSequence seq;
        final ServerWorld world;
        final int x, y, z;
        double msptSum, msptMax;
        int ticks;

        Active(ResonatorSequence seq, ServerWorld world, int x, int y, int z) {
            this.seq = seq;
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private static final List<Active> ACTIVE = new ArrayList<>();
    private static int ids;
    private static long tickStart;

    private Resonators() {
    }

    /** From WeaponHooks.init. */
    public static void init() {
        ServerTickEvents.START_SERVER_TICK.register(s -> tickStart = System.nanoTime());
        ServerTickEvents.END_SERVER_TICK.register(s -> tick());
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> ACTIVE.clear());
    }

    static int start(FireRequest req, ResonatorSettings.Params p) {
        var pt = req.point();
        FabricResonatorHost host = new FabricResonatorHost(req.world(), pt.x, pt.y, pt.z, req.shooter(), p);
        ResonatorSequence seq = new ResonatorSequence(host, pt.x, pt.y, pt.z, p, ++ids);
        ACTIVE.add(new Active(seq, req.world(), req.block().getX(), req.block().getY(), req.block().getZ()));
        return seq.id();
    }

    public static int active() {
        return ACTIVE.size();
    }

    /** Stops every running strike (no log line). */
    public static int stopAll() {
        int n = ACTIVE.size();
        ACTIVE.clear();
        return n;
    }

    private static void tick() {
        if (ACTIVE.isEmpty()) return;
        double tickMs = tickStart == 0 ? 0 : (System.nanoTime() - tickStart) / 1e6;
        for (Active a : new ArrayList<>(ACTIVE)) {
            if (a.seq.age() > 0) { // this server tick so far (the strike's previous tick is in it)
                a.msptSum += tickMs;
                a.msptMax = Math.max(a.msptMax, tickMs);
                a.ticks++;
            }
            long t0 = System.nanoTime();
            try {
                a.seq.tick();
            } catch (RuntimeException e) {
                UnstableWeapons.LOG.error("resonator #{} failed", a.seq.id(), e);
                ACTIVE.remove(a);
                continue;
            }
            a.seq.account(System.nanoTime() - t0);
            if (a.seq.done()) {
                ACTIVE.remove(a);
                WeaponSupport.done(ResonatorSettings.WEAPON, "default", a.x, a.y, a.z, a.seq.summary()
                        + String.format(Locale.ROOT, ", server mspt avg %.2f max %.2f", a.msptSum / Math.max(1, a.ticks), a.msptMax));
            }
        }
    }
}
