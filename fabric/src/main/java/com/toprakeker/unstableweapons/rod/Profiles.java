package com.toprakeker.unstableweapons.rod;

import com.toprakeker.unstableweapons.compat.Nbt;
import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.rod.PlayerProfile;
import com.toprakeker.unstableweapons.common.settings.SettingsSchema;
import com.toprakeker.unstableweapons.core.ArsenalState;
import com.toprakeker.unstableweapons.core.NbtMaps;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Personal settings + presets per player (ArsenalState section "players": uuid -> {settings, presets}).
 * Profiles are cached so /orbital settings edits the same object it saves.
 */
public final class Profiles {

    private final Map<String, PlayerProfile> cache = new HashMap<>();
    private SettingsSchema schema;

    /** Built on first use, after every weapon registered (one durability / displayName key per weapon). */
    public SettingsSchema schema() {
        if (schema == null) schema = PlayerProfile.schema(UnstableWeapons.get().weapons().ids());
        return schema;
    }

    public void clear() {
        cache.clear();
    }

    /** Defaults for the console / non-players. */
    public PlayerProfile defaults() {
        return new PlayerProfile(schema());
    }

    public PlayerProfile of(ServerPlayerEntity p) {
        if (p == null) return defaults();
        return of(p.getEntityWorld().getServer(), p.getUuidAsString());
    }

    public PlayerProfile of(MinecraftServer server, String uuid) {
        return cache.computeIfAbsent(uuid, k -> {
            PlayerProfile prof = new PlayerProfile(schema());
            NbtCompound sec = ArsenalState.get(server).section(ArsenalState.SECTION_PLAYERS);
            Nbt.compound(sec, uuid).ifPresent(c -> prof.load(NbtMaps.fromNbt(c)));
            return prof;
        });
    }

    public void save(ServerPlayerEntity p) {
        if (p == null) return;
        MinecraftServer server = p.getEntityWorld().getServer();
        String uuid = p.getUuidAsString();
        PlayerProfile prof = cache.get(uuid);
        if (prof == null) return;
        ArsenalState state = ArsenalState.get(server);
        state.section(ArsenalState.SECTION_PLAYERS).put(uuid, NbtMaps.toNbt(prof.toMap()));
        state.markDirty();
    }
}
