package com.toprakeker.unstableweapons.global;

import com.toprakeker.unstableweapons.common.global.GlobalKeys;
import com.toprakeker.unstableweapons.common.global.Proximity;
import com.toprakeker.unstableweapons.common.settings.Settings;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

/**
 * Proximity messages on Fabric: the mixins in mixin/global route chat (PlayerManager broadcast loop), join
 * (onPlayerConnect), leave (ServerPlayNetworkHandler.cleanUp) and death (ServerPlayerEntity.onDeath) lines through
 * here. Rules in common Proximity: same dimension, within range of the subject; the subject always sees it; the
 * console log keeps every line.
 */
public final class ProximityMessages {

    private ProximityMessages() {
    }

    public static boolean enabled() {
        return Globals.global().getBool(GlobalKeys.PROXIMITY);
    }

    public static boolean reaches(ServerPlayerEntity subject, ServerPlayerEntity recipient) {
        Settings g = Globals.global();
        if (subject == null || recipient == null) return true;
        boolean same = subject.getEntityWorld() == recipient.getEntityWorld();
        return Proximity.reaches(g.getBool(GlobalKeys.PROXIMITY), subject == recipient || subject.getUuid().equals(recipient.getUuid()),
                same, same ? subject.squaredDistanceTo(recipient) : Double.MAX_VALUE, g.getDouble(GlobalKeys.PROXIMITY_RANGE));
    }

    /** Replacement for PlayerManager.broadcast(text, overlay) about {@code subject}. */
    public static void broadcastNear(PlayerManager pm, ServerPlayerEntity subject, Text text, boolean overlay) {
        pm.getServer().sendMessage(text);
        for (ServerPlayerEntity p : pm.getPlayerList()) {
            if (reaches(subject, p)) p.sendMessage(text, overlay);
        }
    }
}
