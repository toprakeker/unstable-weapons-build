package com.toprakeker.unstableweapons.menu;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.menu.Click;
import com.toprakeker.unstableweapons.common.settings.SettingsCommands;
import com.toprakeker.unstableweapons.core.Msg;
import com.toprakeker.unstableweapons.core.Permissions;
import java.util.List;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Menu branches of /orbital:
 * <pre>
 * /orbital menu                                   open the main menu (bare /orbital does the same for players)
 * /orbital give &lt;targets&gt; menu                    the Weapon Menu star (right click opens the menu)
 * /orbital menu click &lt;player&gt; &lt;left|right|shift_left|shift_right&gt; &lt;button name&gt;   (op, tests) click a button of
 *                                                 the player's open menu through its screen handler
 * /orbital menu show &lt;player&gt;                     (op, tests) log the open page's buttons and slots
 * </pre>
 */
public final class MenuCommands {

    private MenuCommands() {
    }

    public static void register(LiteralArgumentBuilder<ServerCommandSource> root) {
        root.then(CommandManager.literal("menu").executes(c -> open(c.getSource()))
                .then(CommandManager.literal("click").requires(Permissions::isAdmin)
                        .then(CommandManager.argument("player", EntityArgumentType.player())
                                .then(CommandManager.argument("click", StringArgumentType.word())
                                        .suggests((c, b) -> SettingsCommands.suggestMatching(
                                                List.of("left", "right", "shift_left", "shift_right"), b))
                                        .then(CommandManager.argument("name", StringArgumentType.greedyString())
                                                .executes(c -> click(c.getSource(), EntityArgumentType.getPlayer(c, "player"),
                                                        StringArgumentType.getString(c, "click"),
                                                        StringArgumentType.getString(c, "name")))))))
                .then(CommandManager.literal("show").requires(Permissions::isAdmin)
                        .then(CommandManager.argument("player", EntityArgumentType.player()).executes(c -> {
                            String d = Menus.describe(EntityArgumentType.getPlayer(c, "player"));
                            UnstableWeapons.LOG.info("menu page of {}: {}", EntityArgumentType.getPlayer(c, "player").getName().getString(), d);
                            Msg.FEEDBACK.info(c.getSource(), d);
                            return 1;
                        }))));
        // merged into the existing "give <targets>" node (Brigadier merges children with the same name)
        root.then(CommandManager.literal("give").requires(s -> UnstableWeapons.get().permissions().canUse(s))
                .then(CommandManager.argument("targets", EntityArgumentType.players())
                        .then(CommandManager.literal("menu").executes(c -> {
                            int n = 0;
                            for (ServerPlayerEntity p : EntityArgumentType.getPlayers(c, "targets")) {
                                if (!p.getInventory().insertStack(MenuItems.menuStar())) p.dropItem(MenuItems.menuStar(), false);
                                n++;
                            }
                            return Msg.ok(c.getSource(), "Gave the Weapon Menu star to " + n + " player(s)") * Math.max(1, n);
                        }))));
    }

    /** /orbital menu: the menu for players, the text help for the console. */
    public static int open(ServerCommandSource src) {
        ServerPlayerEntity p = src.getPlayer();
        if (p == null) return com.toprakeker.unstableweapons.command.OrbitalCommand.help(src, "1");
        Menus.open(p);
        return 1;
    }

    private static int click(ServerCommandSource src, ServerPlayerEntity p, String click, String name) throws CommandSyntaxException {
        String err = Menus.clickByName(p, name, Click.parse(click));
        if (err != null) return Msg.fail(src, err);
        UnstableWeapons.LOG.info("menu: clicked '{}' ({}) for {}", name, click, p.getName().getString());
        return Msg.ok(src, "Clicked '" + name + "'");
    }
}
