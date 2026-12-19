package com.toprakeker.unstableweapons.global;

import com.toprakeker.unstableweapons.compat.Compat;
import com.toprakeker.unstableweapons.common.global.GlobalKeys;
import com.toprakeker.unstableweapons.common.global.Immortality;
import com.toprakeker.unstableweapons.common.global.Performance;
import com.toprakeker.unstableweapons.common.global.Proximity;
import com.toprakeker.unstableweapons.common.settings.Settings;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.WorldLoadEvent;

/**
 * Paper event side of the globals: Smart Immortality (damage event), performance mode (explosion yield 0 for
 * orbital entities), proximity chat / join / leave / death messages, pearl game rule on world load.
 * Death kick and the death sound / ban live in DeathHandler.
 */
public final class GlobalsListener implements Listener {

    // ------------------------------------------------------------------ Smart Immortality

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !ImmortalityService.isImmortal(p)) return;
        boolean bypass = Compat.damage() != null
                ? Compat.damage().bypassesInvulnerability(e)
                : e.getCause() == EntityDamageEvent.DamageCause.VOID || e.getCause().name().equals("KILL");
        if (!Immortality.mustClamp(p.getHealth(), e.getFinalDamage(), ImmortalityService.holdsTotem(p), bypass)) return;
        // the hit would take the player below half a heart: it lands as "health = half a heart" instead
        e.setCancelled(true);
        p.setHealth(Immortality.FLOOR);
        p.playHurtAnimation(0);
    }

    // ------------------------------------------------------------------ performance mode

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        if (Performance.suppressDrops(Globals.global().getBool(GlobalKeys.PERFORMANCE_MODE), e.getEntity().getScoreboardTags())) {
            e.setYield(0f);
        }
    }

    // ------------------------------------------------------------------ proximity messages

    static boolean reaches(Player subject, Player recipient) {
        Settings g = Globals.global();
        if (subject == null || recipient == null) return true;
        boolean same = subject.getWorld().equals(recipient.getWorld());
        return Proximity.reaches(g.getBool(GlobalKeys.PROXIMITY), subject.getUniqueId().equals(recipient.getUniqueId()), same,
                same ? subject.getLocation().distanceSquared(recipient.getLocation()) : Double.MAX_VALUE,
                g.getDouble(GlobalKeys.PROXIMITY_RANGE));
    }

    private static boolean enabled() {
        return Globals.global().getBool(GlobalKeys.PROXIMITY);
    }

    /** Console + every online player in range of {@code subject}. */
    public static void sendNear(Player subject, Component msg) {
        Bukkit.getConsoleSender().sendMessage(msg);
        for (Player p : Bukkit.getOnlinePlayers()) if (reaches(subject, p)) p.sendMessage(msg);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        if (!enabled()) return;
        Player sender = e.getPlayer();
        e.viewers().removeIf(a -> a instanceof Player r && !reaches(sender, r));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoin(PlayerJoinEvent e) {
        Component msg = e.joinMessage();
        if (!enabled() || msg == null) return;
        e.joinMessage(null);
        sendNear(e.getPlayer(), msg);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent e) {
        Component msg = e.quitMessage();
        if (!enabled() || msg == null) return;
        e.quitMessage(null);
        sendNear(e.getPlayer(), msg);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent e) {
        Component msg = e.deathMessage();
        if (!enabled() || msg == null) return;
        e.deathMessage(null);
        sendNear(e.getEntity(), msg);
    }

    // ------------------------------------------------------------------ pearl disappear

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        Globals.apply(e.getWorld());
    }
}
