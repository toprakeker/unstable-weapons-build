package com.toprakeker.unstableweapons.death;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.DurationParser;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.core.ArsenalState;
import java.util.Date;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

/** TOS death features driven by global settings: proximity messages, death sound, death ban. */
public final class DeathHandler implements Listener {

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        UnstableWeaponsPlugin plugin = UnstableWeaponsPlugin.get();
        Settings g = plugin.config().global();
        Player victim = event.getEntity();
        String name = victim.getName();
        if (g.getBool("messages.proximity")) {
            double range = g.getDouble("messages.proximity.range");
            Component msg = Component.text(name + " died");
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p == victim || (p.getWorld() == victim.getWorld() && p.getLocation().distance(victim.getLocation()) <= range)) {
                    p.sendMessage(msg);
                }
            }
        }
        boolean ban = g.getBool("deathban");
        if (ban || g.getBool("death.sound")) playDeathSound(victim, g);
        if (!ban) return;
        ArsenalState state = plugin.state();
        int deaths = state.addDeath(victim.getUniqueId().toString());
        int limit = g.getInt("deathban.deaths");
        plugin.getLogger().info("Player " + name + " has died " + deaths + " time(s). Deaths until ban: " + Math.max(0, limit - deaths));
        if (deaths < limit) return;
        state.resetDeaths(victim.getUniqueId().toString());
        Bukkit.getScheduler().runTaskLater(plugin, () -> punish(victim, g), g.getInt("deathban.delay") * 20L);
    }

    private static void playDeathSound(Player victim, Settings g) {
        Location at = victim.getLocation();
        double range = g.getDouble("death.sound.range");
        for (Player p : victim.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(at) > range * range) continue;
            p.playSound(at, g.getString("death.sound.id"), SoundCategory.PLAYERS, 1.0f, 1.0f);
        }
    }

    @SuppressWarnings("deprecation")
    private static void punish(Player victim, Settings g) {
        DurationParser.Duration duration = DurationParser.parse(g.getString("deathban.duration"));
        if (duration == null) duration = DurationParser.parse("-1");
        String reason = g.getString("deathban.message").replace("%death.ban.duration%", duration.describe());
        if (duration.kind() != DurationParser.Kind.KICK) {
            Date expires = duration.kind() == DurationParser.Kind.PERMANENT ? null
                    : new Date(System.currentTimeMillis() + duration.seconds() * 1000L);
            Bukkit.getBanList(BanList.Type.NAME).addBan(victim.getName(), reason, expires, "Server");
        }
        Player online = Bukkit.getPlayer(victim.getUniqueId());
        if (online != null) online.kick(Component.text(reason).color(NamedTextColor.WHITE));
    }
}
