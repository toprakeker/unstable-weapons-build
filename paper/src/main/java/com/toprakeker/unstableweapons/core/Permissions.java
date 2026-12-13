package com.toprakeker.unstableweapons.core;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.bukkit.entity.Player;

/**
 * Who may run what (same rules as Fabric): admins have unstableweapons.admin (ops, console); users are admins,
 * players with a timed grant and trusted players (state section "trust": uuid -> name).
 */
public final class Permissions {

    private final Map<String, Long> timed = new HashMap<>();

    public static boolean isAdmin(CommandSourceStack src) {
        return src.getSender() instanceof org.bukkit.command.ConsoleCommandSender
                || src.getSender().hasPermission(ArsenalIds.PERM_ADMIN);
    }

    public boolean canUse(CommandSourceStack src) {
        if (isAdmin(src)) return true;
        return src.getSender() instanceof Player p && (hasTimedGrant(p.getName()) || isTrusted(p));
    }

    public boolean isTrusted(Player p) {
        return UnstableWeaponsPlugin.get().state().section(ArsenalState.SECTION_TRUST).contains(p.getUniqueId().toString());
    }

    public void grant(String player, int seconds) {
        timed.put(player.toLowerCase(Locale.ROOT), System.currentTimeMillis() + seconds * 1000L);
    }

    public boolean hasTimedGrant(String player) {
        String key = player.toLowerCase(Locale.ROOT);
        Long until = timed.get(key);
        if (until == null) return false;
        if (until < System.currentTimeMillis()) {
            timed.remove(key);
            return false;
        }
        return true;
    }
}
