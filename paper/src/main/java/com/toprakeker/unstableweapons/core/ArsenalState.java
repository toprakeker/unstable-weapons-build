package com.toprakeker.unstableweapons.core;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Persistent data, plugins/UnstableWeapons/state.yml (flushed every second when dirty and on disable).
 * Same content as the Fabric PersistentState: burned rod uuids, death counts and one free-form section per
 * feature (SECTION_* names). Edit the section in place and call {@link #markDirty()}.
 */
public final class ArsenalState {

    public static final String SECTION_RODS = "rods";
    public static final String SECTION_TRUST = "trust";
    public static final String SECTION_MAGAZINES = "magazines";
    public static final String SECTION_NULL_TOTEMS = "nullTotems";
    public static final String SECTION_PLAYERS = "players";
    public static final String SECTION_GLOBAL = "global";

    private final JavaPlugin plugin;
    private final File file;
    private final Set<String> burned = new HashSet<>();
    private final Map<String, Integer> deaths = new HashMap<>();
    private final YamlConfiguration sections = new YamlConfiguration();
    private boolean dirty;

    public ArsenalState(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "state.yml");
        sections.options().pathSeparator('/');
        if (file.exists()) {
            YamlConfiguration y = new YamlConfiguration();
            y.options().pathSeparator('/');
            try {
                y.load(file);
            } catch (Exception e) {
                plugin.getLogger().warning("state.yml unreadable: " + e);
            }
            burned.addAll(y.getStringList("burned"));
            ConfigurationSection d = y.getConfigurationSection("deaths");
            if (d != null) for (String k : d.getKeys(false)) deaths.put(k, d.getInt(k));
            ConfigurationSection s = y.getConfigurationSection("sections");
            if (s != null) for (String k : s.getKeys(false)) sections.set(k, s.get(k));
        }
    }

    public boolean isBurned(String itemUuid) {
        return itemUuid != null && burned.contains(itemUuid);
    }

    public void burn(String itemUuid) {
        if (itemUuid != null && burned.add(itemUuid)) dirty = true;
    }

    public int addDeath(String playerUuid) {
        int n = deaths.merge(playerUuid, 1, Integer::sum);
        dirty = true;
        return n;
    }

    public void resetDeaths(String playerUuid) {
        if (deaths.remove(playerUuid) != null) dirty = true;
    }

    /** The live section of a feature (created empty on first use). Call {@link #markDirty()} after changing it. */
    public ConfigurationSection section(String name) {
        ConfigurationSection s = sections.getConfigurationSection(name);
        if (s == null) {
            s = sections.createSection(name);
            dirty = true;
        }
        return s;
    }

    public void markDirty() {
        dirty = true;
    }

    /** Writes the file when something changed. */
    public void flush() {
        if (!dirty) return;
        dirty = false;
        YamlConfiguration y = new YamlConfiguration();
        y.options().pathSeparator('/');
        y.set("burned", new ArrayList<>(burned));
        ConfigurationSection d = y.createSection("deaths");
        deaths.forEach(d::set);
        ConfigurationSection s = y.createSection("sections");
        for (String k : sections.getKeys(false)) s.set(k, sections.get(k));
        try {
            plugin.getDataFolder().mkdirs();
            y.save(file);
        } catch (Exception e) {
            plugin.getLogger().warning("could not write state.yml: " + e);
        }
    }
}
