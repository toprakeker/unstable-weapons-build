package com.toprakeker.unstableweapons.weapon;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.pattern.Patterns;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.BuiltinWeapons;
import com.toprakeker.unstableweapons.common.weapon.WeaponInfo;
import com.toprakeker.unstableweapons.common.wither.WitherParams;
import com.toprakeker.unstableweapons.common.wither.WitherType;
import com.toprakeker.unstableweapons.weapon.wither.WitherStrike;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;

/** Orbital Wither Cannon 1.0.8 merged in; running strikes are ticked by the plugin every tick. */
public final class WitherCannonWeapon implements Weapon {

    private final List<WitherStrike> strikes = new ArrayList<>();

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
        Settings s = req.settings();
        WitherType type = Patterns.WITHERS.getOrDefault(s.getString("type"));
        Settings system = UnstableWeaponsPlugin.get().config().system(info().system());
        s = s.copy(); // Orbital+ style keys: shots-amount, density, range (0 = classic shots / skulls / radius)
        s.setValue("shots", com.toprakeker.unstableweapons.common.weapon.WeaponSystems.witherShots(s.getInt("shots"), s.getInt("shots-amount")));
        s.setValue("skulls", com.toprakeker.unstableweapons.common.weapon.WeaponSystems.witherSkulls(s.getInt("skulls"), s.getDouble("density")));
        WitherParams p = WitherParams.of(system, s);
        double radius = com.toprakeker.unstableweapons.common.weapon.WeaponSystems.witherRadius(s.getDouble("radius"), s.getDouble("range"));
        Player owner = req.player();
        if (owner != null && req.source() == FireRequest.Source.ROD) {
            owner.getWorld().playSound(owner.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 1.0f, 0.6f);
        }
        WitherStrike strike = new WitherStrike(req.world(), req.point(), owner, p, type, radius, p.shots(),
                UnstableWeaponsPlugin.get().getLogger());
        strike.interval(s.getInt("interval"));
        strikes.add(strike);
        strike.tick();
        return FireResult.ok(strike.spawned(), "wither cannon " + type.id() + ": " + p.shots() + " salvos, radius "
                + radius + ", " + strike.spawned() + " skulls in the first salvo");
    }

    public void tick() {
        if (!strikes.isEmpty()) strikes.removeIf(st -> !st.tick());
    }

    public int stopAll() {
        int n = strikes.size();
        strikes.forEach(WitherStrike::cancel);
        strikes.clear();
        return n;
    }
}
