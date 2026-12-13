package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.core.ItemData;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/**
 * Everything a weapon needs to fire (Paper twin of the Fabric record).
 *
 * @param block    target block (x, y, z) in {@code world}
 * @param point    exact target point; rods and commands give the centre of the block's top face
 * @param shooter  player / entity that fired, or null
 * @param itemData snapshot of the item's data (empty for commands)
 */
public record FireRequest(World world, int x, int y, int z, Vector point, Entity shooter, Settings settings,
                          ItemData.Snapshot itemData, Source source) {

    public enum Source { ROD, ITEM, COMMAND, OTHER }

    public static FireRequest at(Block b, Entity shooter, Settings settings, ItemData.Snapshot data, Source source) {
        return new FireRequest(b.getWorld(), b.getX(), b.getY(), b.getZ(), topCentre(b.getX(), b.getY(), b.getZ()),
                shooter, settings, data, source);
    }

    public static Vector topCentre(int x, int y, int z) {
        return new Vector(x + 0.5, y + 1.0, z + 0.5);
    }

    public Player player() {
        return shooter instanceof Player p ? p : null;
    }

    public FireRequest withShooter(Entity s) {
        return new FireRequest(world, x, y, z, point, s, settings, itemData, source);
    }
}
