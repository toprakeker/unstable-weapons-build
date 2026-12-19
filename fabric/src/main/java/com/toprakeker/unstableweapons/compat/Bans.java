package com.toprakeker.unstableweapons.compat;

import com.mojang.authlib.GameProfile;
import java.util.Date;
import net.minecraft.server.BannedPlayerEntry;
import net.minecraft.server.PlayerConfigEntry;

/** 1.21.11 version. Game calls whose shape changed between Minecraft versions; the fabric-&lt;version&gt;/ folders replace this file (same methods). Keep each a thin pass-through. */
public final class Bans {

    private Bans() {
    }

    public static BannedPlayerEntry entry(GameProfile profile, Date created, String source, Date expires, String reason) {
        return new BannedPlayerEntry(new PlayerConfigEntry(profile), created, source, expires, reason);
    }
}
