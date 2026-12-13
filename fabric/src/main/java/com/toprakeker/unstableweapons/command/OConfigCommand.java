package com.toprakeker.unstableweapons.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.global.ImmortalList;
import com.toprakeker.unstableweapons.common.settings.SettingsCommands;
import com.toprakeker.unstableweapons.core.Msg;
import com.toprakeker.unstableweapons.core.Permissions;
import com.toprakeker.unstableweapons.global.Globals;
import com.toprakeker.unstableweapons.global.ImmortalityService;
import java.util.Map;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

/**
 * /oconfig &lt;key...&gt; [value] | list | reset | immortality add|remove|list (ops / console only; trusted players are
 * refused). Every key of ArsenalSchemas.GLOBAL becomes a sub-command automatically; every change is saved and
 * pushed into the game (Globals.apply).
 */
public final class OConfigCommand {

    private OConfigCommand() {
    }

    public static void register(CommandDispatcher<ServerCommandSource> d) {
        LiteralArgumentBuilder<ServerCommandSource> root = CommandManager.literal("oconfig").requires(Permissions::isAdmin);
        SettingsCommands.attach(root, ArsenalSchemas.GLOBAL, c -> UnstableWeapons.get().config().global(), Msg.FEEDBACK,
                c -> {
                    UnstableWeapons.get().configFile().save();
                    Globals.apply(c.getSource().getServer());
                });
        // list: the settings plus the immortal players (replaces the generated list command)
        root.then(CommandManager.literal("list").executes(c -> {
            Msg.FEEDBACK.info(c.getSource(), "--- global ---");
            for (String line : UnstableWeapons.get().config().global().describe()) Msg.FEEDBACK.info(c.getSource(), line);
            Msg.FEEDBACK.info(c.getSource(), ImmortalList.describe(ImmortalityService.read(c.getSource().getServer())));
            return 1;
        }));
        root.then(immortality());
        d.register(root);
    }

    private static LiteralArgumentBuilder<ServerCommandSource> immortality() {
        return CommandManager.literal("immortality")
                .then(CommandManager.literal("add")
                        .then(CommandManager.argument("player", EntityArgumentType.players()).executes(OConfigCommand::add)))
                .then(CommandManager.literal("remove")
                        .then(CommandManager.argument("player", StringArgumentType.word())
                                .suggests((c, b) -> SettingsCommands.suggestMatching(
                                        ImmortalList.names(ImmortalityService.read(c.getSource().getServer())), b))
                                .executes(OConfigCommand::remove)))
                .then(CommandManager.literal("list").executes(c -> {
                    Msg.FEEDBACK.info(c.getSource(), ImmortalList.describe(ImmortalityService.read(c.getSource().getServer())));
                    return 1;
                }));
    }

    private static int add(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        MinecraftServer server = c.getSource().getServer();
        Map<String, String> list = ImmortalityService.read(server);
        int added = 0;
        var players = EntityArgumentType.getPlayers(c, "player");
        if (players.isEmpty()) return Msg.fail(c.getSource(), "No player was found");
        for (ServerPlayerEntity p : players) {
            ImmortalList.Result r = ImmortalList.add(list, p.getUuidAsString(), p.getName().getString());
            if (r.ok()) {
                added++;
                Msg.ok(c.getSource(), r.message());
                p.sendMessage(Text.literal("You are now immortal (never below half a heart)"), true);
            } else {
                Msg.fail(c.getSource(), r.message());
            }
        }
        ImmortalityService.write(server, list);
        return added;
    }

    private static int remove(CommandContext<ServerCommandSource> c) {
        MinecraftServer server = c.getSource().getServer();
        Map<String, String> list = ImmortalityService.read(server);
        String who = StringArgumentType.getString(c, "player");
        // an online player's current name also matches a renamed entry by uuid
        ServerPlayerEntity online = server.getPlayerManager().getPlayer(who);
        if (online != null && list.containsKey(online.getUuidAsString())) who = online.getUuidAsString();
        ImmortalList.Result r = ImmortalList.remove(list, who);
        if (!r.ok()) return Msg.fail(c.getSource(), r.message());
        ImmortalityService.write(server, list);
        return Msg.ok(c.getSource(), r.message());
    }
}
