package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.compat.Compat;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.BuiltinWeapons;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.util.Vector;

/** Railgun (TOS). From an item: along the shooter's look; from a command: straight down from 32 blocks up. */
public final class RailgunWeapon implements Weapon {

    public static final double SIGMA = 0.0075;

    @Override
    public WeaponInfo info() {
        return BuiltinWeapons.RAILGUN;
    }

    @Override
    public int delayTicks(Settings s) {
        return s.getInt("delay");
    }

    @Override
    public FireResult fire(FireRequest req) {
        Settings s = req.settings();
        Entity shooter = req.shooter();
        if (req.source() != FireRequest.Source.COMMAND && req.source() != FireRequest.Source.OTHER && shooter == null) {
            return FireResult.fail("shooter is gone");
        }
        Location from;
        Vector look;
        if (shooter instanceof LivingEntity le && req.source() != FireRequest.Source.COMMAND) {
            from = le.getEyeLocation();
            look = from.getDirection();
        } else if (shooter != null) {
            // command strike with an executing entity (Orbital+): from 50 blocks above the shooter, aimed at the target
            from = shooter.getLocation().add(0, 50, 0);
            from.setWorld(req.world());
            look = req.point().clone().subtract(from.toVector()).normalize();
        } else {
            from = req.point().clone().add(new Vector(0, 32, 0)).toLocation(req.world());
            look = new Vector(0, -1, 0);
        }
        World world = from.getWorld();
        int amount = s.getInt("amount");
        double[][] dirs = com.toprakeker.unstableweapons.common.weapon.RailgunAim.directions(look.getX(), look.getY(),
                look.getZ(), amount, s.getDouble("accuracy"), s.getDouble("precision"), ThreadLocalRandom.current());
        double velocity = s.getDouble("velocity");
        double damage = s.getDouble("damage");
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int i = 0; i < amount; i++) {
            Vector dir = new Vector(dirs[i][0], dirs[i][1], dirs[i][2]);
            Compat.spawn(world, from, Arrow.class, a -> {
                if (shooter instanceof ProjectileSource ps) a.setShooter(ps);
                a.addScoreboardTag(ArsenalIds.RAILGUN_TAG);
                a.setDamage(damage);
                a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                a.setVelocity(dir.clone().multiply(velocity));
            });
        }
        return FireResult.ok(amount, amount + " arrows");
    }
}
