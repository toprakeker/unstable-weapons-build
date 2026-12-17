package com.toprakeker.unstableweapons.weapon.extra;

import com.toprakeker.unstableweapons.weapon.BossWeapon;
import com.toprakeker.unstableweapons.weapon.MafiaWeapon;
import com.toprakeker.unstableweapons.weapon.MagazineWeapon;
import com.toprakeker.unstableweapons.weapon.NullTotemWeapon;
import com.toprakeker.unstableweapons.weapon.StasisTotemWeapon;
import com.toprakeker.unstableweapons.weapon.ThornsWeapon;
import com.toprakeker.unstableweapons.weapon.WeaponRegistry;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;

/** Wiring of the weapons agent's weapons (called from UnstableWeapons, two lines). */
public final class WeaponHooks {

    private WeaponHooks() {
    }

    public static void registerWeapons(WeaponRegistry weapons) {
        weapons.register(new BossWeapon());
        weapons.register(new MafiaWeapon());
        weapons.register(new ThornsWeapon());
        weapons.register(new NullTotemWeapon());
        weapons.register(new StasisTotemWeapon());
        weapons.register(new MagazineWeapon());
        weapons.register(new com.toprakeker.unstableweapons.weapon.resonator.ResonatorWeapon());
    }

    /** Must run before RodHandler registers its UseItemCallback (the hook memory has to see the reel first). */
    public static void init() {
        com.toprakeker.unstableweapons.weapon.resonator.Resonators.init(); // Sonic Resonator strikes
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (world.isClient() || !(player instanceof ServerPlayerEntity sp)) return ActionResult.PASS;
            return HookMemory.onUse(sp, hand);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            ThornsMachines.tick(server);
            Magazines.tick(server);
            BarrelStasis.tick(server);
            StrikeLog.tick(server);
        });
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) ->
                ThornsMachines.onDeath(entity.getUuid()));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            ThornsMachines.stopAll();
            Magazines.kill(null);
        });
    }
}
