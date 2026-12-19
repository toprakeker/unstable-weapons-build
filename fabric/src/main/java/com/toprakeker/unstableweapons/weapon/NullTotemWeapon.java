package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.compat.Entities;
import com.toprakeker.unstableweapons.compat.Nbt;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.UuidList;
import com.toprakeker.unstableweapons.common.weapon.VoidRule;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import com.toprakeker.unstableweapons.core.ArsenalState;
import com.toprakeker.unstableweapons.core.ItemData;
import com.toprakeker.unstableweapons.weapon.extra.WeaponSupport;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.server.world.ServerWorld;

/**
 * Totem of Null (Orbital+): when the holder's totem pops, after {@code delay} ticks every player tagged on that
 * totem (/orbital nullTotem tag) is sent to the void below its column (mafia depth, y = -83) and
 * {@code windCharges} breeze wind charges are fired straight down around it. Tags live in ArsenalState section
 * nullTotems, keyed by the totem's uuid. Debug fire: the subject is the victim.
 */
public final class NullTotemWeapon implements Weapon {

    public static final WeaponInfo INFO = new WeaponInfo(WeaponKeys.NULL_TOTEM, WeaponKeys.SYS_NULL_TOTEM, "Totem of Null",
            WeaponInfo.ItemBase.TOTEM, WeaponInfo.Trigger.COMMAND);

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
        List<Entity> victims = new ArrayList<>();
        Entity subject = WeaponSupport.subject(req);
        if (subject != null) victims.add(subject);
        else {
            String totem = ItemData.uuid(req.itemData());
            String tags = totem == null ? "" : Nbt.string(ArsenalState.get(server).section(ArsenalState.SECTION_NULL_TOTEMS), totem).orElse("");
            String linked = Nbt.string(req.itemData(), WeaponKeys.THORNS_TARGETS).orElse("");
            for (UuidList.Entry e : UuidList.parse(linked.isEmpty() ? tags : tags.isEmpty() ? linked : tags + "," + linked)) {
                Entity v = WeaponSupport.entity(server, e.id());
                if (v != null && v.isAlive()) victims.add(v);
            }
        }
        if (victims.isEmpty()) return FireResult.ok(0, "no tagged player online");
        int charges = req.settings().getInt("windCharges");
        int depth = MafiaWeapon.configuredDepth();
        List<String> names = new ArrayList<>();
        int spawned = 0;
        for (Entity v : victims) {
            names.add(MafiaWeapon.sendToVoid(v, depth));
            spawned += windCharges((ServerWorld) v.getEntityWorld(), v.getX(), v.getZ(), charges);
        }
        return FireResult.ok(spawned, String.join(", ", names) + " sent to the void, " + spawned + " wind charges");
    }

    static int windCharges(ServerWorld world, double x, double z, int count) {
        double y = world.getBottomY() - 1;
        int n = 0;
        for (double[] o : VoidRule.windChargeOffsets(count, ThreadLocalRandom.current())) {
            Entity c = Entities.create(EntityType.BREEZE_WIND_CHARGE, world, SpawnReason.TRIGGERED);
            if (c == null) continue;
            c.refreshPositionAndAngles(x + o[0], y, z + o[2], 0f, 0f);
            c.setVelocity(0, VoidRule.WIND_CHARGE_VY, 0);
            c.addCommandTag(WeaponKeys.NULL_CHARGE_TAG);
            if (world.spawnEntity(c)) n++;
        }
        return n;
    }
}
