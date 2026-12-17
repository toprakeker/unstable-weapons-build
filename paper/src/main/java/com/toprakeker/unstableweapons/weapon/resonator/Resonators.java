package com.toprakeker.unstableweapons.weapon.resonator;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.resonator.ResonatorSequence;
import com.toprakeker.unstableweapons.common.resonator.ResonatorSettings;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import com.toprakeker.unstableweapons.weapon.extra.WeaponSupport;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

/** Running Sonic Resonator strikes (Paper twin), ticked by a 1-tick task; tick times from ServerTickEndEvent. */
public final class Resonators implements Listener {

    private static final class Active {
        final ResonatorSequence seq;
        final int x, y, z;
        double msptSum, msptMax;
        int ticks;

        Active(ResonatorSequence seq, int x, int y, int z) {
            this.seq = seq;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private static final List<Active> ACTIVE = new ArrayList<>();
    private static int ids;

    private Resonators() {
    }

    /** From WeaponHooks.init. */
    public static void init(JavaPlugin plugin) {
        Bukkit.getPluginManager().registerEvents(new Resonators(), plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, Resonators::tick, 1L, 1L);
    }

    static int start(FireRequest req, ResonatorSettings.Params p) {
        var pt = req.point();
        PaperResonatorHost host = new PaperResonatorHost(req.world(), pt.getX(), pt.getY(), pt.getZ(), req.shooter(), p);
        ResonatorSequence seq = new ResonatorSequence(host, pt.getX(), pt.getY(), pt.getZ(), p, ++ids);
        ACTIVE.add(new Active(seq, req.x(), req.y(), req.z()));
        return seq.id();
    }

    public static int active() {
        return ACTIVE.size();
    }

    public static int stopAll() {
        int n = ACTIVE.size();
        ACTIVE.clear();
        return n;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTickEnd(ServerTickEndEvent e) {
        double ms = e.getTickDuration();
        for (Active a : ACTIVE) {
            if (a.seq.age() == 0) continue;
            a.msptSum += ms;
            a.msptMax = Math.max(a.msptMax, ms);
            a.ticks++;
        }
    }

    private static void tick() {
        if (ACTIVE.isEmpty()) return;
        for (Active a : new ArrayList<>(ACTIVE)) {
            long t0 = System.nanoTime();
            try {
                a.seq.tick();
            } catch (RuntimeException ex) {
                UnstableWeaponsPlugin.get().getLogger().log(Level.SEVERE, "resonator #" + a.seq.id() + " failed", ex);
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
