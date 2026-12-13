package com.toprakeker.unstableweapons.rod;

import com.toprakeker.unstableweapons.UnstableWeaponsPlugin;
import com.toprakeker.unstableweapons.common.rod.PlayerProfile;
import com.toprakeker.unstableweapons.common.settings.SettingsSchema;
import com.toprakeker.unstableweapons.core.ArsenalState;
import com.toprakeker.unstableweapons.core.YamlMaps;
import java.util.HashMap;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

/** Personal settings + presets per player (state.yml sections/players/&lt;uuid&gt;), cached (Paper twin). */
public final class Profiles {

    private final Map<String, PlayerProfile> cache = new HashMap<>();
    private SettingsSchema schema;

    public SettingsSchema schema() {
        if (schema == null) schema = PlayerProfile.schema(UnstableWeaponsPlugin.get().weapons().ids());
        return schema;
    }

    public void clear() {
        cache.clear();
    }

    public PlayerProfile defaults() {
        return new PlayerProfile(schema());
    }

    public PlayerProfile of(Player p) {
        if (p == null) return defaults();
        return of(p.getUniqueId().toString());
    }

    public PlayerProfile of(String uuid) {
        return cache.computeIfAbsent(uuid, k -> {
            PlayerProfile prof = new PlayerProfile(schema());
            ConfigurationSection sec = UnstableWeaponsPlugin.get().state().section(ArsenalState.SECTION_PLAYERS)
                    .getConfigurationSection(uuid);
            if (sec != null) prof.load(YamlMaps.fromSection(sec));
            return prof;
        });
    }

    public void save(Player p) {
        if (p == null) return;
        String uuid = p.getUniqueId().toString();
        PlayerProfile prof = cache.get(uuid);
        if (prof == null) return;
        ArsenalState state = UnstableWeaponsPlugin.get().state();
        ConfigurationSection players = state.section(ArsenalState.SECTION_PLAYERS);
        players.set(uuid, null);
        YamlMaps.write(players.createSection(uuid), prof.toMap());
        state.markDirty();
    }
}
