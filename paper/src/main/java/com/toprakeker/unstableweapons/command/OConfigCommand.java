package com.toprakeker.unstableweapons.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.global.ImmortalList;
import com.toprakeker.unstableweapons.common.settings.SettingsCommands;
import com.toprakeker.unstableweapons.core.Msg;
import com.toprakeker.unstableweapons.core.Permissions;
import com.toprakeker.unstableweapons.global.Globals;
import com.toprakeker.unstableweapons.global.ImmortalityService;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * /oconfig &lt;key...&gt; [value] | list | reset | immortality add|remove|list, generated from ArsenalSchemas.GLOBAL
 * (admins only; trusted players are refused). Every change is saved and pushed into the game (Globals.apply).
 */
public final class OConfigCommand {

    private OConfigCommand() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> build() {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("oconfig").requires(Permissions::isAdmin);
        SettingsCommands.attach(root, ArsenalSchemas.GLOBAL, c -> UnstableWeaponsPlugin.get().config().global(),
                Msg.FEEDBACK, c -> {
                    UnstableWeaponsPlugin.get().configFile().save();
                    Globals.apply();
                });
        root.then(Commands.literal("list").executes(c -> {
            Msg.FEEDBACK.info(c.getSource(), "--- global ---");
            for (String line : UnstableWeaponsPlugin.get().config().global().describe()) Msg.FEEDBACK.info(c.getSource(), line);
            Msg.FEEDBACK.info(c.getSource(), ImmortalList.describe(ImmortalityService.read()));
            return 1;
        }));
        root.then(Commands.literal("immortality")
                .then(Commands.literal("add")
                        .then(Commands.argument("player", ArgumentTypes.players()).executes(OConfigCommand::add)))
                .then(Commands.literal("remove")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .suggests((c, b) -> SettingsCommands.suggestMatching(ImmortalList.names(ImmortalityService.read()), b))
                                .executes(OConfigCommand::remove)))
                .then(Commands.literal("list").executes(c -> {
                    Msg.FEEDBACK.info(c.getSource(), ImmortalList.describe(ImmortalityService.read()));
                    return 1;
                })));
        return root;
    }

    private static int add(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        Map<String, String> list = ImmortalityService.read();
        int added = 0;
        var players = c.getArgument("player", PlayerSelectorArgumentResolver.class).resolve(c.getSource());
        if (players.isEmpty()) return Msg.fail(c.getSource().getSender(), "No player was found");
        for (Player p : players) {
            ImmortalList.Result r = ImmortalList.add(list, p.getUniqueId().toString(), p.getName());
            if (r.ok()) {
                added++;
                Msg.ok(c.getSource().getSender(), r.message());
                p.sendActionBar(Component.text("You are now immortal (never below half a heart)"));
            } else {
                Msg.fail(c.getSource().getSender(), r.message());
            }
        }
        ImmortalityService.write(list);
        return added;
    }

    private static int remove(CommandContext<CommandSourceStack> c) {
        Map<String, String> list = ImmortalityService.read();
        String who = StringArgumentType.getString(c, "player");
        Player online = Bukkit.getPlayerExact(who);
        if (online != null && list.containsKey(online.getUniqueId().toString())) who = online.getUniqueId().toString();
        ImmortalList.Result r = ImmortalList.remove(list, who);
        if (!r.ok()) return Msg.fail(c.getSource().getSender(), r.message());
        ImmortalityService.write(list);
        return Msg.ok(c.getSource().getSender(), r.message());
    }
}
