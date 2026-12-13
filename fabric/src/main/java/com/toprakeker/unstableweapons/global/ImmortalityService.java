package com.toprakeker.unstableweapons.global;

import com.toprakeker.unstableweapons.common.global.GlobalKeys;
import com.toprakeker.unstableweapons.common.global.Immortality;
import com.toprakeker.unstableweapons.core.ArsenalState;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Smart Immortality on Fabric. The list lives in ArsenalState section "global" -> "immortal" (uuid -> name).
 * {@link #afterDamage} runs at the end of PlayerEntity.applyDamage (ImmortalityMixin), before vanilla checks for
 * death, so a clamped player simply is not dead; a lethal hit while holding a totem is left alone (the totem pops).
 */
public final class ImmortalityService {

    private ImmortalityService() {
    }

    private static NbtCompound store(MinecraftServer server) {
        NbtCompound g = ArsenalState.get(server).section(ArsenalState.SECTION_GLOBAL);
        NbtCompound list = g.getCompound(GlobalKeys.IMMORTAL).orElse(null);
        if (list == null) {
            list = new NbtCompound();
            g.put(GlobalKeys.IMMORTAL, list);
        }
        return list;
    }

    /** Copy as uuid -> name. */
    public static Map<String, String> read(MinecraftServer server) {
        Map<String, String> out = new LinkedHashMap<>();
        NbtCompound list = store(server);
        for (String k : list.getKeys()) out.put(k, list.getString(k).orElse(k));
        return out;
    }

    public static void write(MinecraftServer server, Map<String, String> map) {
        NbtCompound g = ArsenalState.get(server).section(ArsenalState.SECTION_GLOBAL);
        NbtCompound list = new NbtCompound();
        map.forEach(list::putString);
        g.put(GlobalKeys.IMMORTAL, list);
        ArsenalState.get(server).markDirty();
    }

    public static boolean isImmortal(ServerPlayerEntity p) {
        MinecraftServer server = p.getEntityWorld().getServer();
        if (server == null) return false;
        NbtCompound g = ArsenalState.get(server).section(ArsenalState.SECTION_GLOBAL);
        return g.getCompound(GlobalKeys.IMMORTAL).map(l -> l.contains(p.getUuidAsString())).orElse(false);
    }

    public static boolean holdsTotem(ServerPlayerEntity p) {
        return p.getMainHandStack().contains(DataComponentTypes.DEATH_PROTECTION)
                || p.getOffHandStack().contains(DataComponentTypes.DEATH_PROTECTION);
    }

    public static void afterDamage(ServerPlayerEntity p, DamageSource source) {
        if (!isImmortal(p)) return;
        double h = Immortality.clampedHealth(p.getHealth(), holdsTotem(p), source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY));
        if (!Double.isNaN(h)) p.setHealth((float) h);
    }
}
