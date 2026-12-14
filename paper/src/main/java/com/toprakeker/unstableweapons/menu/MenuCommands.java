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
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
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

    private static Player player(CommandSourceStack src) {
        return src.getExecutor() instanceof Player p ? p : src.getSender() instanceof Player p2 ? p2 : null;
    }

    private static List<Player> players(CommandContext<CommandSourceStack> c, String arg) throws CommandSyntaxException {
        return c.getArgument(arg, PlayerSelectorArgumentResolver.class).resolve(c.getSource());
    }

    public static void register(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.literal("menu").executes(c -> open(c.getSource()))
                .then(Commands.literal("click").requires(Permissions::isAdmin)
                        .then(Commands.argument("player", ArgumentTypes.player())
                                .then(Commands.argument("click", StringArgumentType.word())
                                        .suggests((c, b) -> SettingsCommands.suggestMatching(
                                                List.of("left", "right", "shift_left", "shift_right"), b))
                                        .then(Commands.argument("name", StringArgumentType.greedyString()).executes(c -> {
                                            Player p = players(c, "player").get(0);
                                            String err = Menus.clickByName(p, StringArgumentType.getString(c, "name"),
                                                    Click.parse(StringArgumentType.getString(c, "click")));
                                            if (err != null) return Msg.fail(c.getSource().getSender(), err);
                                            return Msg.ok(c.getSource().getSender(), "Clicked '" + StringArgumentType.getString(c, "name") + "'");
                                        })))))
                .then(Commands.literal("show").requires(Permissions::isAdmin)
                        .then(Commands.argument("player", ArgumentTypes.player()).executes(c -> {
                            Player p = players(c, "player").get(0);
                            String d = Menus.describe(p);
                            UnstableWeaponsPlugin.get().getLogger().info("menu page of " + p.getName() + ": " + d);
                            c.getSource().getSender().sendMessage(d);
                            return 1;
                        }))));
        // merged into the existing "give <targets>" node (Brigadier merges children with the same name)
        root.then(Commands.literal("give").requires(s -> UnstableWeaponsPlugin.get().permissions().canUse(s))
                .then(Commands.argument("targets", ArgumentTypes.players())
                        .then(Commands.literal("menu").executes(c -> {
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
    public static int open(CommandSourceStack src) {
        Player p = player(src);
        if (p == null) return com.toprakeker.unstableweapons.command.OrbitalCommand.help(src, "1");
        Menus.open(p);
        return 1;
    }
}
