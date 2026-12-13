package com.toprakeker.unstableweapons.death;

import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.DurationParser;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.core.ArsenalState;
import java.util.Date;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.BannedPlayerEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerConfigEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Death features driven by global settings: death sound (death.sound, or always with deathban, as in TOS), the
 * death ban (TOS) and death kick (death.kick: kicked one tick after dying). Proximity death / chat / join / leave
 * messages are mixins (mixin/global, global/ProximityMessages).
 */
public final class DeathHandler {

    public void onDeath(ServerPlayerEntity victim, DamageSource source) {
        Settings g = UnstableWeapons.get().config().global();
        MinecraftServer server = victim.getEntityWorld().getServer();
        String name = victim.getName().getString();

        boolean ban = g.getBool("deathban");
        if (ban || g.getBool("death.sound")) playDeathSound(server, victim, g);
        if (g.getBool(com.toprakeker.unstableweapons.common.global.GlobalKeys.PEARL_DISAPPEAR)) {
            com.toprakeker.unstableweapons.global.Globals.discardPearls(server, victim.getUuid());
        }
        if (g.getBool("death.kick")) {
            java.util.UUID id = victim.getUuid();
            UnstableWeapons.get().scheduler().after(server, 1, () -> {
                ServerPlayerEntity online = server.getPlayerManager().getPlayer(id);
                if (online != null) online.networkHandler.disconnect(
                        Text.literal(com.toprakeker.unstableweapons.common.global.GlobalKeys.DEATH_KICK_MESSAGE));
            });
            UnstableWeapons.LOG.info("death.kick: kicking {}", name);
        }
        if (!ban) return;

        ArsenalState state = ArsenalState.get(server);
        int deaths = state.addDeath(victim.getUuidAsString());
        int limit = g.getInt("deathban.deaths");
        UnstableWeapons.LOG.info("Player {} has died {} time(s). Deaths until ban: {}", name, deaths, Math.max(0, limit - deaths));
        if (deaths < limit) return;
        state.resetDeaths(victim.getUuidAsString());
        UnstableWeapons.get().scheduler().after(server, g.getInt("deathban.delay") * 20, () -> punish(server, victim, g));
    }

    private static void playDeathSound(MinecraftServer server, ServerPlayerEntity victim, Settings g) {
        Identifier id = Identifier.tryParse(g.getString("death.sound.id"));
        if (id == null) return;
        RegistryEntry<SoundEvent> sound = RegistryEntry.of(SoundEvent.of(id));
        double range = g.getDouble("death.sound.range");
        double x = victim.getX(), y = victim.getY(), z = victim.getZ();
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (p.getEntityWorld() != victim.getEntityWorld()) continue;
            if (p.squaredDistanceTo(x, y, z) > range * range) continue;
            p.networkHandler.sendPacket(new PlaySoundS2CPacket(sound, SoundCategory.PLAYERS, x, y, z, 1.0f, 1.0f,
                    p.getRandom().nextLong()));
        }
    }

    private static void punish(MinecraftServer server, ServerPlayerEntity victim, Settings g) {
        DurationParser.Duration duration = DurationParser.parse(g.getString("deathban.duration"));
        if (duration == null) duration = DurationParser.parse("-1");
        Text reason = Text.literal(g.getString("deathban.message").replace("%death.ban.duration%", duration.describe()));
        if (duration.kind() != DurationParser.Kind.KICK) {
            Date expires = duration.kind() == DurationParser.Kind.PERMANENT ? null
                    : new Date(System.currentTimeMillis() + duration.seconds() * 1000L);
            server.getPlayerManager().getUserBanList().add(new BannedPlayerEntry(
                    new PlayerConfigEntry(victim.getGameProfile()), new Date(), "Server", expires, reason.getString()));
        }
        ServerPlayerEntity online = server.getPlayerManager().getPlayer(victim.getUuid());
        if (online != null) online.networkHandler.disconnect(reason);
    }
}
