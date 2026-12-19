package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.compat.Entities;
import com.toprakeker.unstableweapons.compat.Nbt;
import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.VoidRule;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.weapon.extra.HookMemory;
import com.toprakeker.unstableweapons.weapon.extra.WeaponSupport;
import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;

/**
 * Mafia Rod (Orbital+): the entity hooked by the rod is teleported at once to the same x, z, {@code depth} blocks
 * below the world bottom (y = -83 in a normal Overworld) and falls out of the world. Victim: the debug-fire
 * subject, else what the reeled bobber had hooked, else the nearest living entity within 3 blocks of the target
 * point (a rod mode that fires at the bobber position, or /orbital strike &lt;pos&gt; mafia).
 */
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
        var server = req.world().getServer();
        Entity victim = WeaponSupport.subject(req);
        if (victim == null) {
            UUID hooked = parse(Nbt.string(req.itemData(), WeaponKeys.HOOKED).orElse(""));
            if (hooked == null) hooked = HookMemory.take(req.shooter(), server.getTicks());
            victim = WeaponSupport.entity(server, hooked);
        }
        if (victim == null) victim = WeaponSupport.nearestLiving(req.world(), req.point(), 3.0, req.shooter());
        if (victim == null) return FireResult.fail("nothing hooked");
        int depth = req.settings().getInt("depth");
        String name = sendToVoid(victim, depth);
        int charges = NullTotemWeapon.windCharges((net.minecraft.server.world.ServerWorld) victim.getEntityWorld(), victim.getX(),
                victim.getZ(), req.settings().getInt("windCharges"));
        return FireResult.ok(charges, name + " sent to the void, " + charges + " wind charges");
    }

    /** Teleports to the void below the entity's column. @return the victim's name */
    public static String sendToVoid(Entity victim, int depth) {
        ServerWorld w = (ServerWorld) victim.getEntityWorld();
        double y = VoidRule.voidY(w.getBottomY(), depth);
        String name = victim.getName().getString();
        Entities.teleport(victim, w, victim.getX(), y, victim.getZ(), victim.getYaw(), victim.getPitch());
        UnstableWeapons.LOG.info("void: {} -> {} {} {}", name, Math.round(victim.getX()), y, Math.round(victim.getZ()));
        return name;
    }

    private static UUID parse(String s) {
        try {
            return s.isEmpty() ? null : UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Mafia depth from the config (null totem uses the same depth). */
    public static int configuredDepth() {
        return UnstableWeapons.get().config().system(WeaponKeys.SYS_MAFIA).getInt("depth");
    }
}
