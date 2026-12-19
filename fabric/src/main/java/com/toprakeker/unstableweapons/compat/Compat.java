package com.toprakeker.unstableweapons.compat;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.world.rule.GameRules;

/** 1.21.11 version. Game calls whose shape changed between Minecraft versions; the fabric-&lt;version&gt;/ folders replace this file (same methods). Keep each a thin pass-through. */
public final class Compat {

    private Compat() {
    }

    /** Ops (permission level 2) and the console. */
    public static boolean isAdmin(ServerCommandSource src) {
        return CommandManager.GAMEMASTERS_CHECK.allows(src.getPermissions());
    }

    /** Game rule ender_pearls_vanish_on_death; null when this game version has no such rule. */
    public static Boolean pearlsVanish(MinecraftServer server) {
        return server.getOverworld().getGameRules().getValue(GameRules.ENDER_PEARLS_VANISH_ON_DEATH);
    }

    public static void setPearlsVanish(MinecraftServer server, boolean vanish) {
        server.getOverworld().getGameRules().setValue(GameRules.ENDER_PEARLS_VANISH_ON_DEATH, vanish, server);
    }
}
