package com.toprakeker.unstableweapons.weapon.airdefense;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.command.Cmd;
import com.toprakeker.unstableweapons.command.CommandSource;
import com.toprakeker.unstableweapons.common.airdefense.AirDefenseField;
import com.toprakeker.unstableweapons.core.Msg;
import com.toprakeker.unstableweapons.core.Permissions;
import java.util.Locale;
import org.bukkit.Bukkit;

/** Paper twin of the Fabric AirDefenseCommands: {@code /orbital airdefense stop | stats} (no test flyers: no Carpet). */
public final class AirDefenseCommands {

    private AirDefenseCommands() {
    }

    public static void register(LiteralArgumentBuilder<CommandSource> root) {
        root.then(Cmd.literal("airdefense").requires(Permissions::isAdmin)
                .then(Cmd.literal("stop").executes(c -> Msg.ok(c.getSource().getSender(),
                        "Stopped " + AirDefenses.stopAll() + " Air Defense fountain(s).")))
                .then(Cmd.literal("stats").executes(c -> {
                    String s = String.format(Locale.ROOT, "Air Defense: %d running, %d TNT in flight, server mspt %.2f | last: %s",
                            AirDefenseField.running().size(), AirDefenseField.aliveAll(), Bukkit.getAverageTickTime(), AirDefenses.last());
                    UnstableWeaponsPlugin.get().getLogger().info(s);
                    return Msg.ok(c.getSource().getSender(), s);
                })));
    }
}
