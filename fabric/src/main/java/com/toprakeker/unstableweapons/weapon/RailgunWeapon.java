package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.BuiltinWeapons;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

/**
 * Railgun (TOS): fast arrows along the shooter's look direction with gaussian scatter (accuracy / precision, see
 * RailgunAim). Command strikes with an executing entity fire from 50 blocks above it at the target (Orbital+);
 * without one (console) they come straight down onto the target point from 32 blocks above.
 */
public final class RailgunWeapon implements Weapon {

    /** Per-axis scatter of an arrow, per block of "precision". */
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
        ServerWorld world;
        Vec3d from, look;
        if (shooter != null && req.source() != FireRequest.Source.COMMAND) {
            world = (ServerWorld) shooter.getEntityWorld();
            from = shooter.getEyePos();
            look = shooter.getRotationVector();
        } else if (shooter != null) {
            // command strike with an executing entity (Orbital+): from 50 blocks above the shooter, aimed at the target
            world = req.world();
            from = shooter.getEntityPos().add(0, 50, 0);
            look = req.point().subtract(from).normalize();
        } else {
            world = req.world();
            from = req.point().add(0, 32, 0);
            look = new Vec3d(0, -1, 0);
        }
        int amount = s.getInt("amount");
        double[][] dirs = com.toprakeker.unstableweapons.common.weapon.RailgunAim.directions(look.x, look.y, look.z, amount,
                s.getDouble("accuracy"), s.getDouble("precision"), ThreadLocalRandom.current());
        double velocity = s.getDouble("velocity");
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int i = 0; i < amount; i++) {
            ArrowEntity arrow = new ArrowEntity(world, from.x, from.y, from.z, new ItemStack(Items.ARROW), null);
            if (shooter != null) arrow.setOwner(shooter);
            arrow.addCommandTag(ArsenalIds.RAILGUN_TAG); // death message never names the shooter (DamageSourceMixin)
            arrow.setDamage(s.getDouble("damage"));
            arrow.pickupType = PersistentProjectileEntity.PickupPermission.DISALLOWED;
            Vec3d dir = new Vec3d(dirs[i][0], dirs[i][1], dirs[i][2]);
            arrow.setVelocity(dir.multiply(velocity));
            world.spawnEntity(arrow);
        }
        return FireResult.ok(amount, amount + " arrows");
    }
}
