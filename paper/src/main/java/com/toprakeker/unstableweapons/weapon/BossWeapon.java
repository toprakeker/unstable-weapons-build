package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.compat.Compat;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.BossTypes;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Difficulty;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Wither;

/** Boss Cannon (Paper twin): {@code amount} bosses at the target column, one block above the target block. */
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
        Class<? extends Mob> cls = switch (type) {
            case "wither" -> Wither.class;
            case "creaking" -> Compat.entityClass("Creaking", Mob.class); // 1.21.4+
            default -> Warden.class;
        };
        if (cls == null) return FireResult.fail(type + " does not exist on this Minecraft version");
        double[] p = BossTypes.spawnPoint(req.x(), req.y(), req.z());
        World world = req.world();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        int spawned = 0;
        for (int i = 0; i < amount; i++) {
            Location at = new Location(world, p[0], p[1], p[2], rng.nextFloat() * 360f, 0f);
            Entity e = Compat.spawn(world, at, cls, m -> {
                m.setRemoveWhenFarAway(false);
                m.addScoreboardTag(WeaponKeys.BOSS_TAG);
            });
            if (e.isValid()) spawned++;
        }
        boolean peaceful = world.getDifficulty() == Difficulty.PEACEFUL;
        return FireResult.ok(spawned, spawned + " " + type + (peaceful ? " (peaceful: vanilla removes them)" : ""));
    }
}
