package com.toprakeker.unstableweapons.weapon.airdefense;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.airdefense.AirDefenseField;
import com.toprakeker.unstableweapons.common.airdefense.AirDefenseSettings;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Random;
import java.util.Set;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Paper twin of the Fabric AirDefenses: running fountains, ticked every server tick. Our TNT is not persistent (never
 * saved with its chunk), so it can never come back as normal block-breaking TNT after a restart.
 */
public final class AirDefenses implements Listener {

    static final Set<TNTPrimed> LIVE = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Random RNG = new Random();
    private static double lastTickMs;
    private static String last = "no Air Defense fired yet";

    /** From WeaponHooks.init. */
    public static void init(JavaPlugin plugin) {
        Bukkit.getPluginManager().registerEvents(new AirDefenses(), plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, AirDefenses::tick, 1L, 1L);
    }

    static int start(FireRequest req, AirDefenseSettings.Params p) {
        var pt = req.point();
        PaperAirDefenseHost host = new PaperAirDefenseHost(req.world(), p, req.x(), req.y(), req.z(), req.shooter());
        AirDefenseField f = AirDefenseField.start(host, p, pt.getX(), pt.getY(), pt.getZ(), RNG);
        req.world().playSound(new Location(req.world(), f.launchX(), f.launchY(), f.launchZ()), Sound.ENTITY_GENERIC_EXPLODE,
                SoundCategory.BLOCKS, 4.0f, 0.6f);
        return f.id();
    }

    static void finished(String summary) {
        last = summary;
    }

    public static String last() {
        return last;
    }

    public static int stopAll() {
        int n = AirDefenseField.stopAll();
        for (TNTPrimed t : LIVE.toArray(new TNTPrimed[0])) t.remove();
        LIVE.clear();
        return n;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTickEnd(ServerTickEndEvent e) {
        lastTickMs = e.getTickDuration();
    }

    /** Totem pops during one of our blasts count for its fountain. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTotem(EntityResurrectEvent e) {
        if (AirDefenseField.blasting() != null) AirDefenseField.onTotemPop(e.getEntity().getUniqueId().toString(), e.getEntity().getName());
    }

    private static void tick() {
        if (AirDefenseField.running().isEmpty()) return;
        try {
            AirDefenseField.tickAll(lastTickMs);
        } catch (RuntimeException ex) {
            UnstableWeaponsPlugin.get().getLogger().log(Level.SEVERE, "air defense failed", ex);
        }
    }
}
