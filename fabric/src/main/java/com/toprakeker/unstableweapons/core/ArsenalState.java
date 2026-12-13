package com.toprakeker.unstableweapons.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.datafixer.DataFixTypes;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;
import net.minecraft.world.PersistentStateType;

/**
 * World saved data (world/data/unstableweapons.dat), survives restarts.
 * <ul>
 *   <li>{@code burned}: item uuids of rods that already fired (one-use rods, dupe protection);</li>
 *   <li>{@code deaths}: death counts for the death ban;</li>
 *   <li>{@code sections}: one free-form NbtCompound per feature, see the SECTION_* names. Edit the compound
 *   returned by {@link #section} in place and call {@link #markDirty()}.</li>
 * </ul>
 */
public final class ArsenalState extends PersistentState {

    /** Unstable-mode rod bobbers (rods agent). */
    public static final String SECTION_RODS = "rods";
    /** Trusted players: uuid -> name (rods/core agent). */
    public static final String SECTION_TRUST = "trust";
    /** Per-player strike magazines (weapons agent). */
    public static final String SECTION_MAGAZINES = "magazines";
    /** Totem of Null tag lists, keyed by totem uuid (weapons agent). */
    public static final String SECTION_NULL_TOTEMS = "nullTotems";
    /** Per-player personal settings / presets / feedback toggle. */
    public static final String SECTION_PLAYERS = "players";
    /** Immortal players and other global switches that are data, not config (globals agent). */
    public static final String SECTION_GLOBAL = "global";

    private static final Codec<ArsenalState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().optionalFieldOf("burned", List.of()).forGetter(s -> List.copyOf(s.burned)),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("deaths", Map.of()).forGetter(s -> s.deaths),
            Codec.unboundedMap(Codec.STRING, NbtCompound.CODEC).optionalFieldOf("sections", Map.of())
                    .forGetter(s -> s.sections)
    ).apply(i, ArsenalState::new));

    private static final PersistentStateType<ArsenalState> TYPE =
            new PersistentStateType<>(ArsenalIds.MOD_ID, ArsenalState::new, CODEC, DataFixTypes.LEVEL);

    private final Set<String> burned = new HashSet<>();
    private final Map<String, Integer> deaths = new HashMap<>();
    private final Map<String, NbtCompound> sections = new HashMap<>();

    public ArsenalState() {
    }

    private ArsenalState(List<String> burned, Map<String, Integer> deaths, Map<String, NbtCompound> sections) {
        this.burned.addAll(burned);
        this.deaths.putAll(deaths);
        sections.forEach((k, v) -> this.sections.put(k, v.copy()));
    }

    /** Stored with the Overworld, shared by every dimension. */
    public static ArsenalState get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE);
    }

    public boolean isBurned(String itemUuid) {
        return itemUuid != null && burned.contains(itemUuid);
    }

    public void burn(String itemUuid) {
        if (itemUuid != null && burned.add(itemUuid)) markDirty();
    }

    public int addDeath(String playerUuid) {
        int n = deaths.merge(playerUuid, 1, Integer::sum);
        markDirty();
        return n;
    }

    public void resetDeaths(String playerUuid) {
        if (deaths.remove(playerUuid) != null) markDirty();
    }

    /** The live compound of a feature (created empty on first use). Call {@link #markDirty()} after changing it. */
    public NbtCompound section(String name) {
        return sections.computeIfAbsent(name, k -> {
            markDirty();
            return new NbtCompound();
        });
    }
}
