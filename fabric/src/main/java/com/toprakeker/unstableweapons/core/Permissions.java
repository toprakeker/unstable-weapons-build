package com.toprakeker.unstableweapons.core;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Who may run what. {@link #isAdmin}: ops (permission level 2) and the console. {@link #canUse}: admins, players
 * with a timed grant (/orbital permissions auth, from TOS /osauth) and trusted players (ArsenalState section
 * "trust": uuid -> name; the trust commands are the rods/core agent's job). Trusted players never get the
 * permissions branch or /oconfig.
 */
public final class Permissions {

    private final Map<String, Long> timed = new HashMap<>();

    public static boolean isAdmin(ServerCommandSource src) {
        return CommandManager.GAMEMASTERS_CHECK.allows(src.getPermissions());
    }

    public boolean canUse(ServerCommandSource src) {
        if (isAdmin(src)) return true;
        ServerPlayerEntity p = src.getPlayer();
        return p != null && (hasTimedGrant(p.getName().getString()) || isTrusted(p));
    }

    public boolean isTrusted(ServerPlayerEntity p) {
        return ArsenalState.get(p.getEntityWorld().getServer()).section(ArsenalState.SECTION_TRUST)
                .contains(p.getUuidAsString());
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
