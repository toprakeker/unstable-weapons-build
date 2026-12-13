package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.BuiltinWeapons;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.DyeColor;
import net.minecraft.util.math.Vec3d;

/**
 * Orbital Wolf (TOS): tamed, armoured, buffed wolves thrown out in every direction. From a rod they spawn at the
 * shooter (TOS); from a command at the target point. Tamed only when a player fired.
 */
public final class WolfWeapon implements Weapon {

    @Override
    public WeaponInfo info() {
        return BuiltinWeapons.WOLF;
    }

    @Override
    public int delayTicks(Settings s) {
        return s.getInt("delay");
    }

    @Override
    public FireResult fire(FireRequest req) {
        Settings s = req.settings();
        ServerPlayerEntity owner = req.player();
        boolean atShooter = req.source() == FireRequest.Source.ROD && req.shooter() != null;
        if (req.source() == FireRequest.Source.ROD && req.shooter() == null) return FireResult.fail("shooter is gone");
        ServerWorld world = atShooter ? (ServerWorld) req.shooter().getEntityWorld() : req.world();
        Vec3d at = atShooter ? req.shooter().getEntityPos() : req.point();
        int amount = s.getInt("amount");
        spawn(world, at, owner, amount, s.getBool("armor"),
                com.toprakeker.unstableweapons.common.weapon.WolfEffects.parse(s.getString("effects")));
        return FireResult.ok(amount, amount + " wolves");
    }

    public static void spawn(ServerWorld world, Vec3d at, ServerPlayerEntity owner, int amount, boolean armor) {
        spawn(world, at, owner, amount, armor, com.toprakeker.unstableweapons.common.weapon.WolfEffects.parse(
                com.toprakeker.unstableweapons.common.weapon.WolfEffects.DEFAULT_TEXT));
    }

    /** @param effects potion effects of every wolf (wolf effects setting; duration -1 = infinite) */
    public static void spawn(ServerWorld world, Vec3d at, ServerPlayerEntity owner, int amount, boolean armor,
                             java.util.List<com.toprakeker.unstableweapons.common.weapon.WolfEffects.Effect> effects) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int i = 0; i < amount; i++) {
            WolfEntity wolf = new WolfEntity(EntityType.WOLF, world);
            wolf.refreshPositionAndAngles(at.x, at.y, at.z, 0f, 0f);
            if (owner != null) wolf.setTamedBy(owner);
            wolf.getAttributeInstance(EntityAttributes.MAX_HEALTH).setBaseValue(40.0);
            wolf.setHealth(40.0f);
            wolf.setComponent(DataComponentTypes.WOLF_COLLAR, DyeColor.RED);
            if (armor) wolf.equipStack(EquipmentSlot.BODY, new ItemStack(Items.WOLF_ARMOR));
            for (var ef : effects) {
                var entry = net.minecraft.registry.Registries.STATUS_EFFECT.getEntry(net.minecraft.util.Identifier.of(ef.id()));
                entry.ifPresent(e -> wolf.addStatusEffect(new StatusEffectInstance(e, ef.duration(), ef.amplifier(), false,
                        !ef.hideParticles())));
            }
            wolf.addCommandTag(ArsenalIds.WOLF_TAG);
            double angle = rng.nextDouble() * (2 * Math.PI);
            double horizontal = 0.57 + rng.nextDouble() * (0.80 - 0.57);
            double vertical = -0.12 + rng.nextDouble() * (0.72 + 0.12);
            wolf.setVelocity(horizontal * Math.cos(angle), vertical, horizontal * Math.sin(angle));
            world.spawnEntity(wolf);
        }
    }
}
