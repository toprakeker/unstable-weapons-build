package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.compat.Compat;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.BuiltinWeapons;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.Material;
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

    private static final EquipmentSlot BODY = Compat.bodySlot();
    private static final Material WOLF_ARMOR = Material.matchMaterial("WOLF_ARMOR");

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
        spawn(at, req.player(), amount, s.getBool("armor"),
                com.toprakeker.unstableweapons.common.weapon.WolfEffects.parse(s.getString("effects")));
        return FireResult.ok(amount, amount + " wolves");
    }

    public static void spawn(Location base, Player owner, int amount, boolean armor) {
        spawn(base, owner, amount, armor, com.toprakeker.unstableweapons.common.weapon.WolfEffects.parse(
                com.toprakeker.unstableweapons.common.weapon.WolfEffects.DEFAULT_TEXT));
    }

    /** @param effects potion effects of every wolf (wolf effects setting; duration -1 = infinite) */
    public static void spawn(Location base, Player owner, int amount, boolean armor,
                             java.util.List<com.toprakeker.unstableweapons.common.weapon.WolfEffects.Effect> effects) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        Location at = base.clone();
        at.setYaw(0f);
        at.setPitch(0f);
        for (int i = 0; i < amount; i++) {
            Compat.spawn(at.getWorld(), at, Wolf.class, wolf -> {
                if (owner != null) {
                    wolf.setTamed(true);
                    wolf.setOwner(owner);
                }
                AttributeInstance inst = wolf.getAttribute(Compat.maxHealth());
                if (inst != null) inst.setBaseValue(40.0);
                wolf.setHealth(40.0);
                wolf.setCollarColor(DyeColor.RED);
                // wolf armor: 1.20.5+ (body slot + item); older servers spawn the wolves without it
                if (armor && wolf.getEquipment() != null && BODY != null && WOLF_ARMOR != null) {
                    wolf.getEquipment().setItem(BODY, new ItemStack(WOLF_ARMOR));
                }
                for (var ef : effects) {
                    org.bukkit.NamespacedKey key = org.bukkit.NamespacedKey.fromString(ef.id());
                    PotionEffectType type = key == null ? null : Compat.effect(key);
                    if (type != null) wolf.addPotionEffect(new PotionEffect(type, ef.duration(), ef.amplifier(), false, !ef.hideParticles()));
                }
                wolf.addScoreboardTag(ArsenalIds.WOLF_TAG);
                double angle = rng.nextDouble() * (2 * Math.PI);
                double horizontal = 0.57 + rng.nextDouble() * (0.80 - 0.57);
                double vertical = -0.12 + rng.nextDouble() * (0.72 + 0.12);
                wolf.setVelocity(new Vector(horizontal * Math.cos(angle), vertical, horizontal * Math.sin(angle)));
            });
        }
    }
}
