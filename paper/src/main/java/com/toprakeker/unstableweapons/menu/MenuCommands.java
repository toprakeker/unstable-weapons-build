package com.toprakeker.unstableweapons.menu;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.menu.Click;
import com.toprakeker.unstableweapons.common.settings.SettingsCommands;
import com.toprakeker.unstableweapons.core.Msg;
import com.toprakeker.unstableweapons.core.Permissions;
import com.toprakeker.unstableweapons.command.CommandSource;
import com.toprakeker.unstableweapons.command.Cmd;
import com.toprakeker.unstableweapons.command.Args;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Menu branches of /orbital on Paper (same grammar as Fabric): {@code menu}, {@code give <targets> menu} (the Weapon
 * Menu star), and the op test hooks {@code menu click <player> <left|right|shift_left|shift_right> <button name>},
 * {@code menu show <player>}.
 */
public final class MenuCommands {

    private MenuCommands() {
    }

    private static Player player(CommandSource src) {
        return src.getExecutor() instanceof Player p ? p : src.getSender() instanceof Player p2 ? p2 : null;
    }

    private static List<Player> players(CommandContext<CommandSource> c, String arg) throws CommandSyntaxException {
        return Args.players(c, arg);
    }

    public static void register(LiteralArgumentBuilder<CommandSource> root) {
        root.then(Cmd.literal("menu").executes(c -> open(c.getSource()))
                .then(Cmd.literal("click").requires(Permissions::isAdmin)
                        .then(Cmd.argument("player", Args.player())
                                .then(Cmd.argument("click", StringArgumentType.word())
                                        .suggests((c, b) -> SettingsCommands.suggestMatching(
                                                List.of("left", "right", "shift_left", "shift_right"), b))
                                        .then(Cmd.argument("name", StringArgumentType.greedyString()).executes(c -> {
                                            Player p = players(c, "player").get(0);
                                            String err = Menus.clickByName(p, StringArgumentType.getString(c, "name"),
                                                    Click.parse(StringArgumentType.getString(c, "click")));
                                            if (err != null) return Msg.fail(c.getSource().getSender(), err);
                                            return Msg.ok(c.getSource().getSender(), "Clicked '" + StringArgumentType.getString(c, "name") + "'");
                                        })))))
                .then(Cmd.literal("show").requires(Permissions::isAdmin)
                        .then(Cmd.argument("player", Args.player()).executes(c -> {
                            Player p = players(c, "player").get(0);
                            String d = Menus.describe(p);
                            UnstableWeaponsPlugin.get().getLogger().info("menu page of " + p.getName() + ": " + d);
                            c.getSource().getSender().sendMessage(d);
                            return 1;
                        }))));
        // merged into the existing "give <targets>" node (Brigadier merges children with the same name)
        root.then(Cmd.literal("give").requires(s -> UnstableWeaponsPlugin.get().permissions().canUse(s))
                .then(Cmd.argument("targets", Args.players())
                        .then(Cmd.literal("menu").executes(c -> {
                            int n = 0;
                            for (Player p : players(c, "targets")) {
                                for (ItemStack left : p.getInventory().addItem(MenuItems.menuStar()).values()) {
                                    p.getWorld().dropItem(p.getLocation(), left);
                                }
                                n++;
                            }
                            return Msg.ok(c.getSource().getSender(), "Gave the Weapon Menu star to " + n + " player(s)") * Math.max(1, n);
                        }))));
    }

    /** /orbital menu: the menu for players, the text help for the console. */
    public static int open(CommandSource src) {
        Player p = player(src);
        if (p == null) return com.toprakeker.unstableweapons.command.OrbitalCommand.help(src, "1");
        Menus.open(p);
        return 1;
    }
}
