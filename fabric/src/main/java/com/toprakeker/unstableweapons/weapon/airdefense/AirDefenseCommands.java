package com.toprakeker.unstableweapons.weapon.airdefense;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.airdefense.AirDefenseField;
import com.toprakeker.unstableweapons.core.Msg;
import com.toprakeker.unstableweapons.core.Permissions;
import java.util.Locale;
import net.minecraft.command.argument.BlockPosArgumentType;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;

/**
 * {@code /orbital airdefense stop | stats} and the op test flyers
 * {@code /orbital debug flyers <pos> <players> [speed] | flyers clear | flyers report}.
 */
public final class AirDefenseCommands {

    private AirDefenseCommands() {
    }

    public static void register(LiteralArgumentBuilder<ServerCommandSource> root) {
        root.then(CommandManager.literal("airdefense").requires(Permissions::isAdmin)
                .then(CommandManager.literal("stop").executes(c -> Msg.ok(c.getSource(), "Stopped " + AirDefenses.stopAll() + " Air Defense fountain(s).")))
                .then(CommandManager.literal("stats").executes(AirDefenseCommands::stats)));
        root.then(CommandManager.literal("debug").requires(Permissions::isAdmin)
                .then(CommandManager.literal("flyers")
                        .then(CommandManager.literal("clear").executes(c -> Msg.ok(c.getSource(), "Removed " + AirDefenseFlyers.clear() + " flyer(s).")))
                        .then(CommandManager.literal("report").executes(c -> {
                            String r = AirDefenseFlyers.report(c.getSource().getServer());
                            UnstableWeapons.LOG.info("air defense flyers: {}", r);
                            return Msg.ok(c.getSource(), r);
                        }))
                        .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
                                .then(CommandManager.argument("players", EntityArgumentType.players())
                                        .executes(c -> flyers(c, 1.6))
                                        .then(CommandManager.argument("speed", DoubleArgumentType.doubleArg(0.05, 5))
                                                .executes(c -> flyers(c, DoubleArgumentType.getDouble(c, "speed"))))))));
    }

    private static int flyers(CommandContext<ServerCommandSource> c, double speed) throws CommandSyntaxException {
        int n = AirDefenseFlyers.add(c.getSource().getWorld(), BlockPosArgumentType.getBlockPos(c, "pos"),
                EntityArgumentType.getPlayers(c, "players"), speed);
        UnstableWeapons.LOG.info("air defense flyers: {} flying", n);
        return Msg.ok(c.getSource(), n + " flyer(s) gliding over the spot.");
    }

    private static int stats(CommandContext<ServerCommandSource> c) {
        double mspt = c.getSource().getServer().getAverageNanosPerTick() / 1e6;
        String s = String.format(Locale.ROOT, "Air Defense: %d running, %d TNT in flight, server mspt %.2f | last: %s",
                AirDefenseField.running().size(), AirDefenseField.aliveAll(), mspt, AirDefenses.last());
        UnstableWeapons.LOG.info(s);
        return Msg.ok(c.getSource(), s);
    }
}
