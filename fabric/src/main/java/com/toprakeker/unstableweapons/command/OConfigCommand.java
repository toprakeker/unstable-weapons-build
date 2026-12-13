package com.toprakeker.unstableweapons.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.settings.SettingsCommands;
import com.toprakeker.unstableweapons.core.Msg;
import com.toprakeker.unstableweapons.core.Permissions;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;

/**
 * /oconfig &lt;key...&gt; [value] | list | reset (ops only, never trusted players). Every key of
 * ArsenalSchemas.GLOBAL becomes a sub-command automatically. Non-setting branches (immortality add/remove/list,
 * ...) are added here with root.then(...).
 */
public final class OConfigCommand {

    private OConfigCommand() {
    }

    public static void register(CommandDispatcher<ServerCommandSource> d) {
        LiteralArgumentBuilder<ServerCommandSource> root = CommandManager.literal("oconfig").requires(Permissions::isAdmin);
        SettingsCommands.attach(root, ArsenalSchemas.GLOBAL, c -> UnstableWeapons.get().config().global(), Msg.FEEDBACK,
                c -> UnstableWeapons.get().configFile().save());
        d.register(root);
    }
}
