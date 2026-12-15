package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.pattern.Patterns;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.BuiltinWeapons;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.common.wither.WitherType;
import com.toprakeker.unstableweapons.weapon.wither.WitherCannon;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;

/**
 * Orbital Wither Cannon 1.0.8 (Paper). The strike is the 1.0.8 Paper code copied into {@code weapon/wither}
 * (Strike, CannonSettings, CannonLimits, SkullPush); this class only maps a {@link FireRequest} onto it. Running
 * strikes are ticked by the plugin every tick, like WitherCannonPlugin.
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
        stack.editMeta(m -> {
            if (m instanceof Damageable d) d.setDamage(Material.FISHING_ROD.getMaxDurability() - 4);
        });
    }

    @Override
    public FireResult fire(FireRequest req) {
        Settings s = req.settings(); // system settings + the item's overrides (radius=, shots=, ...)
        WitherType type = Patterns.WITHERS.getOrDefault(s.getString("type"));
        Settings system = UnstableWeaponsPlugin.get().config().system(info().system());
        double radius = s.getDouble("radius");
        int shots = s.getInt("shots");
        Player owner = req.player();
        if (owner != null && req.source() == FireRequest.Source.ROD) { // WitherCannonPlugin.fire
            owner.getWorld().playSound(owner.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 1.0f, 0.6f);
        }
        int perSalvo = cannon.fire(req.world(), req.point(), owner, system, s, radius, shots, type,
                UnstableWeaponsPlugin.get().getLogger());
        return FireResult.ok(perSalvo, "wither cannon " + type.id() + ": " + shots + " salvos, radius " + radius
                + ", " + perSalvo + " skulls per salvo");
    }

    public void tick() {
        cannon.tick();
    }

    public int stopAll() {
        return cannon.stopAll();
    }
}
