package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.compat.Entities;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.BossTypes;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.world.Difficulty;

/**
 * Boss Cannon (Orbital+): {@code amount} bosses of {@code type} (wither, warden, creaking) at the target column,
 * one block above the target block, all in the same tick after {@code delay}. Tag toa_boss. Bosses need a
 * difficulty other than peaceful (vanilla removes them there).
 */
public final class BossWeapon implements Weapon {

    public static final WeaponInfo INFO = new WeaponInfo(WeaponKeys.BOSS, WeaponKeys.SYS_BOSS, "Boss Cannon",
            WeaponInfo.ItemBase.FISHING_ROD, WeaponInfo.Trigger.CAST);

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
        Settings s = req.settings();
        String type = s.getString("type");
        int amount = s.getInt("amount");
        EntityType<?> et = switch (type) {
            case "wither" -> EntityType.WITHER;
            case "creaking" -> Entities.creaking(); // null before 1.21.2: none spawned
            default -> EntityType.WARDEN;
        };
        double[] p = BossTypes.spawnPoint(req.block().getX(), req.block().getY(), req.block().getZ());
        var world = req.world();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        int spawned = 0;
        for (int i = 0; i < amount; i++) {
            Entity e = Entities.create(et, world, SpawnReason.COMMAND);
            if (e == null) continue;
            e.refreshPositionAndAngles(p[0], p[1], p[2], rng.nextFloat() * 360f, 0f);
            if (e instanceof MobEntity m) {
                m.initialize(world, world.getLocalDifficulty(req.block().up()), SpawnReason.COMMAND, null);
                m.setPersistent();
            }
            e.addCommandTag(WeaponKeys.BOSS_TAG);
            if (world.spawnEntity(e)) spawned++;
        }
        boolean peaceful = world.getDifficulty() == Difficulty.PEACEFUL;
        return FireResult.ok(spawned, spawned + " " + type + (peaceful ? " (peaceful: vanilla removes them)" : ""));
    }
}
