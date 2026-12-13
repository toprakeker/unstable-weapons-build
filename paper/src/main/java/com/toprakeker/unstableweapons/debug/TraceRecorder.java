package com.toprakeker.unstableweapons.debug;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Wolf;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.util.Vector;

/**
 * Debug aid, off unless the JVM runs with -Dtoa.trace=true: one "TOATRACE" log line per TNT, wolf and arrow that
 * spawns (same format as the Fabric twin), so strikes can be counted from the log.
 */
public final class TraceRecorder implements Listener {

    public static void enableIfRequested(UnstableWeaponsPlugin plugin) {
        if (Boolean.getBoolean("toa.trace")) Bukkit.getPluginManager().registerEvents(new TraceRecorder(), plugin);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpawn(EntitySpawnEvent e) {
        Entity en = e.getEntity();
        String type = en instanceof TNTPrimed ? "tnt" : en instanceof Wolf ? "wolf" : en instanceof Arrow ? "arrow" : null;
        if (type == null) return;
        Vector v = en.getVelocity();
        String extra = en instanceof TNTPrimed t ? " fuse=" + t.getFuseTicks() : "";
        UnstableWeaponsPlugin.get().getLogger().info("TOATRACE tick=" + Bukkit.getCurrentTick() + " type=" + type + " dim="
                + en.getWorld().getKey() + " pos=[" + en.getX() + ", " + en.getY() + ", " + en.getZ() + "] motion=[" + v.getX()
                + ", " + v.getY() + ", " + v.getZ() + "] tags=" + en.getScoreboardTags() + extra);
    }
}
