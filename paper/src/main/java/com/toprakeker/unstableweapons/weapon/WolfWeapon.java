package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.BuiltinWeapons;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** Orbital Wolf (TOS). Rod: at the shooter; command: at the target point. Tamed only when a player fired. */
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
        if (req.source() == FireRequest.Source.ROD && req.shooter() == null) return FireResult.fail("shooter is gone");
        Location at = req.source() == FireRequest.Source.ROD ? req.shooter().getLocation()
                : req.point().toLocation(req.world());
        int amount = s.getInt("amount");
        spawn(at, req.player(), amount, s.getBool("armor"));
        return FireResult.ok(amount, amount + " wolves");
    }

    public static void spawn(Location base, Player owner, int amount, boolean armor) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        Location at = base.clone();
        at.setYaw(0f);
        at.setPitch(0f);
        for (int i = 0; i < amount; i++) {
            at.getWorld().spawn(at, Wolf.class, wolf -> {
                if (owner != null) {
                    wolf.setTamed(true);
                    wolf.setOwner(owner);
                }
                AttributeInstance inst = wolf.getAttribute(Attribute.MAX_HEALTH);
                if (inst != null) inst.setBaseValue(40.0);
                wolf.setHealth(40.0);
                wolf.setCollarColor(DyeColor.RED);
                if (armor && wolf.getEquipment() != null) wolf.getEquipment().setItem(EquipmentSlot.BODY, new ItemStack(Material.WOLF_ARMOR));
                wolf.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 3600, 1));
                wolf.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 3600, 1));
                wolf.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 9600, 0));
                wolf.addScoreboardTag(ArsenalIds.WOLF_TAG);
                double angle = rng.nextDouble() * (2 * Math.PI);
                double horizontal = 0.57 + rng.nextDouble() * (0.80 - 0.57);
                double vertical = -0.12 + rng.nextDouble() * (0.72 + 0.12);
                wolf.setVelocity(new Vector(horizontal * Math.cos(angle), vertical, horizontal * Math.sin(angle)));
            });
        }
    }
}
