package com.toprakeker.unstableweapons.command;

import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;

/**
 * Who runs an /orbital or /oconfig command, where and as whom. Same three getters as Paper's CommandSourceStack,
 * which backs it on servers with the Brigadier command API (1.20.6+); older servers build it from the Bukkit sender.
 */
public interface CommandSource {

    CommandSender getSender();

    Location getLocation();

    /** The entity the command runs as (execute as), null for the console / a command block. */
    Entity getExecutor();
}
