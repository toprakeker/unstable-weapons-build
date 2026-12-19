package com.toprakeker.unstableweapons.command;

import com.mojang.brigadier.tree.LiteralCommandNode;
import java.util.List;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Puts the command trees on the server: Paper's Brigadier API where it exists (1.20.6+, native argument types and
 * client-side syntax), plain Bukkit commands parsed by the same tree before that ({@link BukkitCommands}).
 */
public interface CommandPlatform {

    record Tree(LiteralCommandNode<CommandSource> root, String description) {
    }

    void register(JavaPlugin plugin, List<Tree> trees);
}
