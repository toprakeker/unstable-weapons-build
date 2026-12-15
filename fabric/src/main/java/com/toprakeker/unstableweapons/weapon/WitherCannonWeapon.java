package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.pattern.Patterns;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.BuiltinWeapons;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.common.wither.WitherType;
import com.toprakeker.unstableweapons.weapon.wither.CannonConfig;
import com.toprakeker.unstableweapons.weapon.wither.WitherCannon;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;

/**
 * Orbital Wither Cannon 1.0.8. The strike is the 1.0.8 code copied into {@code weapon/wither} (Strike,
 * CannonConfig); this class only maps a {@link FireRequest} onto it. Running strikes are ticked by the mod at the
 * end of every server tick, like WitherCannonMod.
 */
public final class WitherCannonWeapon implements Weapon {

    private final WitherCannon cannon = new WitherCannon();

    @Override
    public WeaponInfo info() {
        return BuiltinWeapons.WITHER;
    }

    @Override
    public int delayTicks(Settings s) {
        return s.getInt("delay");
    }

    @Override
    public void decorate(ItemStack stack) {
        stack.setDamage(stack.getMaxDamage() - 4); // 4 durability left, like the original rod
    }

    @Override
    public FireResult fire(FireRequest req) {
        Settings s = req.settings(); // system settings + the item's overrides (radius=, shots=, ...)
        WitherType type = Patterns.WITHERS.getOrDefault(s.getString("type"));
        Settings system = UnstableWeapons.get().config().system(info().system());
        CannonConfig cfg = WitherCannon.config(system, s);
        double radius = s.getDouble("radius");
        int shots = s.getInt("shots");
        ServerPlayerEntity owner = req.player();
        if (owner != null && req.source() == FireRequest.Source.ROD) { // WitherCannonMod.fire
            req.world().playSound(null, owner.getX(), owner.getY(), owner.getZ(), SoundEvents.BLOCK_BEACON_ACTIVATE,
                    SoundCategory.PLAYERS, 1.0f, 0.6f);
        }
        int perSalvo = cannon.fire(req.world(), req.point(), owner, cfg, radius, shots, type);
        return FireResult.ok(perSalvo, "wither cannon " + type.id() + ": " + shots + " salvos, radius " + radius
                + ", " + perSalvo + " skulls per salvo");
    }

    public void tick() {
        cannon.tick();
    }

    /** @return strikes stopped */
    public int stopAll() {
        return cannon.stopAll();
    }
}
