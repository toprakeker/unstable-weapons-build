package com.toprakeker.unstableweapons.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.settings.SettingsCommands;
import com.toprakeker.unstableweapons.core.Msg;
import com.toprakeker.unstableweapons.core.Permissions;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;

/** /oconfig &lt;key...&gt; [value] | list | reset, generated from ArsenalSchemas.GLOBAL (admins only). */
public final class OConfigCommand {

    private OConfigCommand() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> build() {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("oconfig").requires(Permissions::isAdmin);
        SettingsCommands.attach(root, ArsenalSchemas.GLOBAL, c -> UnstableWeaponsPlugin.get().config().global(),
                Msg.FEEDBACK, c -> UnstableWeaponsPlugin.get().configFile().save());
        return root;
    }
}
