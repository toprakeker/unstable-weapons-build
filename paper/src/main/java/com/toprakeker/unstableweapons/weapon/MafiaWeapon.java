package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.VoidRule;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.weapon.extra.HookMemory;
import com.toprakeker.unstableweapons.weapon.extra.WeaponSupport;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.event.player.PlayerTeleportEvent;

/** Mafia Rod (Paper twin): the hooked entity goes to the void below its column (y = bottom - depth). */
public final class MafiaWeapon implements Weapon {

    public static final WeaponInfo INFO = new WeaponInfo(WeaponKeys.MAFIA, WeaponKeys.SYS_MAFIA, "Mafia Rod",
            WeaponInfo.ItemBase.FISHING_ROD, WeaponInfo.Trigger.REEL);

    @Override
    public WeaponInfo info() {
        return INFO;
    }

    @Override
    public int delayTicks(Settings s) {
        return s.getInt("delay");
    }

    @Override
    public FireResult fire(FireRequest req) {
        Entity victim = WeaponSupport.subject(req);
        if (victim == null && req.itemData() != null) victim = WeaponSupport.entity(parse(req.itemData().getString(WeaponKeys.HOOKED)));
        if (victim == null) victim = WeaponSupport.entity(HookMemory.take(req.shooter()));
        if (victim == null) victim = WeaponSupport.nearestLiving(req.point().toLocation(req.world()), 3.0, req.shooter());
        if (victim == null) return FireResult.fail("nothing hooked");
        Location at = victim.getLocation();
        String name = sendToVoid(victim, req.settings().getInt("depth"));
        int charges = NullTotemWeapon.windCharges(at.getWorld(), at.getX(), at.getZ(), req.settings().getInt("windCharges"));
        return FireResult.ok(charges, name + " sent to the void, " + charges + " wind charges");
    }

    public static String sendToVoid(Entity victim, int depth) {
        Location from = victim.getLocation();
        double y = VoidRule.voidY(from.getWorld().getMinHeight(), depth);
        victim.teleport(new Location(from.getWorld(), from.getX(), y, from.getZ(), from.getYaw(), from.getPitch()),
                PlayerTeleportEvent.TeleportCause.PLUGIN);
        UnstableWeaponsPlugin.get().getLogger().info("void: " + victim.getName() + " -> " + Math.round(from.getX()) + " " + y
                + " " + Math.round(from.getZ()));
        return victim.getName();
    }

    private static java.util.UUID parse(String s) {
        try {
            return s == null || s.isEmpty() ? null : java.util.UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static int configuredDepth() {
        return UnstableWeaponsPlugin.get().config().system(WeaponKeys.SYS_MAFIA).getInt("depth");
    }
}
