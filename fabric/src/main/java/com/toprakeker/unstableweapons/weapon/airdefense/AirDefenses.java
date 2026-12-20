package com.toprakeker.unstableweapons.weapon.airdefense;

import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.airdefense.AirDefenseField;
import com.toprakeker.unstableweapons.common.airdefense.AirDefenseSettings;
import com.toprakeker.unstableweapons.weapon.FireRequest;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Random;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.TntEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;

/**
 * Running Air Defense fountains, ticked at the end of every server tick. TNT of a fountain that is not running any
 * more (server stop, a chunk that unloaded and loaded again) is removed when it loads, so it can never go off as
 * normal block-breaking TNT.
 */
public final class AirDefenses {

    /** Our TNT entities that are in flight right now. */
    static final Set<TntEntity> LIVE = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Random RNG = new Random();
    private static long tickStart;
    private static String last = "no Air Defense fired yet";

    private AirDefenses() {
    }

    /** From WeaponHooks.init. */
    public static void init() {
        ServerTickEvents.START_SERVER_TICK.register(s -> tickStart = System.nanoTime());
        ServerTickEvents.END_SERVER_TICK.register(s -> tick());
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> stopAll());
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof TntEntity tnt && !LIVE.contains(tnt) && entity.getCommandTags().contains(AirDefenseSettings.TNT_TAG)) {
                entity.discard();
            }
        });
        AirDefenseFlyers.init();
    }

    static int start(FireRequest req, AirDefenseSettings.Params p) {
        var pt = req.point();
        FabricAirDefenseHost host = new FabricAirDefenseHost(req.world(), p, req.block(), req.shooter());
        AirDefenseField f = AirDefenseField.start(host, p, pt.x, pt.y, pt.z, RNG);
        req.world().playSound(null, f.launchX(), f.launchY(), f.launchZ(), SoundEvents.ENTITY_GENERIC_EXPLODE.value(),
                SoundCategory.BLOCKS, 4.0f, 0.6f);
        return f.id();
    }

    static void finished(String summary) {
        last = summary;
    }

    public static String last() {
        return last;
    }

    public static int stopAll() {
        int n = AirDefenseField.stopAll();
        for (TntEntity t : LIVE.toArray(new TntEntity[0])) t.discard();
        LIVE.clear();
        return n;
    }

    private static void tick() {
        if (AirDefenseField.running().isEmpty()) return;
        double tickMs = tickStart == 0 ? 0 : (System.nanoTime() - tickStart) / 1e6;
        try {
            AirDefenseField.tickAll(tickMs);
        } catch (RuntimeException e) {
            UnstableWeapons.LOG.error("air defense failed", e);
        }
    }
}
