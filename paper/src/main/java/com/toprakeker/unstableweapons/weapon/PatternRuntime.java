package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.pattern.OscPatternSettings;
import com.toprakeker.unstableweapons.common.pattern.StabBudget;
import com.toprakeker.unstableweapons.common.pattern.StabQueue;
import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.util.Vector;

/**
 * Per-tick work of the nuke / stab patterns on Paper: TNT velocity kicks (counted by the TNT's fuse, so Spigot's
 * max-tnt-per-tick, which skips TNT ticks, does not bend the shape) and the stab column queue with its TNT-per-tick
 * budget; plus the OSC explosion damage multiplier. Starts its task / listener the first time it is used.
 */
public final class PatternRuntime implements Listener {

    private record Kick(TNTPrimed tnt, int kickAtFuse, Vector velocity) {
    }

    private static final List<Kick> KICKS = new ArrayList<>();
    private static final StabQueue STABS = new StabQueue();
    private static final StabBudget BUDGET = new StabBudget();
    private static int cap = 256, targetMs = 45;
    private static double lastTickMs;
    private static boolean hooked;

    private PatternRuntime() {
    }

    public static synchronized void ensureStarted() {
        if (hooked) return;
        hooked = true;
        UnstableWeaponsPlugin plugin = UnstableWeaponsPlugin.get();
        Bukkit.getScheduler().runTaskTimer(plugin, PatternRuntime::tick, 1L, 1L);
        Bukkit.getPluginManager().registerEvents(new PatternRuntime(), plugin);
    }

    /** Overwrite the velocity right before the TNT's {@code age}-th move (see TntSpawn), counted by its fuse. */
    public static void kick(TNTPrimed tnt, int fuse, int age, Vector velocity) {
        ensureStarted();
        if (age <= 1) {
            tnt.setVelocity(velocity);
            return;
        }
        KICKS.add(new Kick(tnt, fuse - (age - 1), velocity));
    }

    /** The stab queue; {@code maxPerTick} / {@code targetMs} (settings of the newest strike) bound its budget. */
    public static StabQueue stabQueue(int maxPerTick, int targetMspt) {
        ensureStarted();
        if (!STABS.busy()) BUDGET.reset();
        cap = maxPerTick;
        targetMs = targetMspt;
        return STABS;
    }

    /** Runs at the start of every tick (= the state at the end of the previous one). */
    private static void tick() {
        if (!KICKS.isEmpty()) {
            for (Iterator<Kick> it = KICKS.iterator(); it.hasNext(); ) {
                Kick k = it.next();
                if (!k.tnt.isValid()) {
                    it.remove();
                } else if (k.tnt.getFuseTicks() <= k.kickAtFuse) {
                    k.tnt.setVelocity(k.velocity);
                    it.remove();
                }
            }
        }
        if (STABS.busy()) STABS.tick(Bukkit.getCurrentTick(), BUDGET.update(lastTickMs, targetMs, cap));
    }

    @EventHandler
    public void onTickEnd(ServerTickEndEvent e) {
        lastTickMs = e.getTickDuration();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof TNTPrimed tnt)) return;
        Set<String> tags = tnt.getScoreboardTags();
        if (tags.isEmpty()) return;
        float m = OscPatternSettings.tagValue(tags, OscPatternSettings.DAMAGE_TAG_PREFIX, 1f);
        if (m != 1f) e.setDamage(e.getDamage() * m);
    }
}
