package com.toprakeker.unstableweapons.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.tree.CommandNode;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ProxiedCommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Servers without Paper's Brigadier command API (1.20.1 - 1.20.5): each tree becomes a Bukkit command whose input
 * is parsed and run by a private dispatcher holding the same tree, tab completion included. The console's
 * /execute ... run does not reach Bukkit commands on those versions, and /execute's position is not passed on.
 */
public final class BukkitCommands implements CommandPlatform {

    @Override
    public void register(JavaPlugin plugin, List<Tree> trees) {
        CommandDispatcher<CommandSource> dispatcher = new CommandDispatcher<>();
        for (Tree t : trees) {
            dispatcher.getRoot().addChild(t.root());
            Bukkit.getCommandMap().register(plugin.getName().toLowerCase(java.util.Locale.ROOT),
                    new TreeCommand(t.root().getName(), t.description(), dispatcher));
        }
    }

    static CommandSource source(CommandSender sender) {
        CommandSender caller = sender instanceof ProxiedCommandSender p ? p.getCallee() : sender;
        Entity executor = caller instanceof Entity e ? e : null;
        Location at;
        if (executor != null) at = executor.getLocation();
        else if (caller instanceof BlockCommandSender b) at = b.getBlock().getLocation().add(0.5, 0.5, 0.5);
        else at = Bukkit.getWorlds().get(0).getSpawnLocation();
        Location loc = at;
        return new CommandSource() {
            @Override
            public CommandSender getSender() {
                return sender;
            }

            @Override
            public Location getLocation() {
                return loc.clone();
            }

            @Override
            public Entity getExecutor() {
                return executor;
            }
        };
    }

    private static final class TreeCommand extends Command {

        private final CommandDispatcher<CommandSource> dispatcher;

        TreeCommand(String name, String description, CommandDispatcher<CommandSource> dispatcher) {
            super(name, description, "/" + name, List.of());
            this.dispatcher = dispatcher;
        }

        private String input(String[] args) {
            return args.length == 0 ? getName() : getName() + " " + String.join(" ", args);
        }

        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            CommandSource src = source(sender);
            ParseResults<CommandSource> parse = dispatcher.parse(input(args), src);
            try {
                dispatcher.execute(parse);
            } catch (CommandSyntaxException e) {
                sender.sendMessage(Component.text(e.getMessage(), NamedTextColor.RED));
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String alias, String[] args) {
            String input = input(args);
            int lastToken = input.lastIndexOf(' ') + 1;
            ParseResults<CommandSource> parse = dispatcher.parse(input, source(sender));
            Suggestions s = dispatcher.getCompletionSuggestions(parse).join();
            List<String> out = new ArrayList<>();
            for (Suggestion sg : s.getList()) {
                String full = input.substring(0, sg.getRange().getStart()) + sg.getText();
                if (full.length() >= lastToken) out.add(full.substring(lastToken));
            }
            return out;
        }

        @Override
        public boolean testPermissionSilent(CommandSender target) {
            CommandSource src = source(target);
            for (CommandNode<CommandSource> n : dispatcher.getRoot().getChildren()) {
                if (n.getName().equals(getName())) return n.canUse(src);
            }
            return false;
        }
    }
}
