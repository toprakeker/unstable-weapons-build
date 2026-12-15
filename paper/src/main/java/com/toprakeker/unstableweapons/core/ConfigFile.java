package com.toprakeker.unstableweapons.core;

import com.toprakeker.unstableweapons.common.config.ArsenalConfig;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * plugins/UnstableWeapons/config.yml: the {@link ArsenalConfig} tree as YAML. The path separator is '/', so dotted
 * setting keys stay flat ("nuke.size": 10 under systems/osc), exactly like the Fabric JSON.
 */
public final class ConfigFile {

    private final JavaPlugin plugin;
    private final File file;
    private final ArsenalConfig config = new ArsenalConfig();

    public ConfigFile(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "config.yml");
    }

    public ArsenalConfig config() {
        return config;
    }

    private static YamlConfiguration yaml() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().pathSeparator('/');
        return y;
    }

    public void load() {
        config.resetAll();
        if (file.exists()) {
            YamlConfiguration y = yaml();
            try {
                y.load(file);
                Map<String, Object> tree = new LinkedHashMap<>();
                ConfigurationSection g = y.getConfigurationSection("global");
                if (g != null) tree.put("global", g.getValues(false));
                ConfigurationSection s = y.getConfigurationSection("systems");
                if (s != null) {
                    Map<String, Object> systems = new LinkedHashMap<>();
                    for (String id : s.getKeys(false)) {
                        ConfigurationSection sys = s.getConfigurationSection(id);
                        if (sys != null) systems.put(id, sys.getValues(false));
                    }
                    tree.put("systems", systems);
                }
                if (y.isList("migrations")) tree.put("migrations", y.getStringList("migrations"));
                List<String> warnings = config.fromTree(tree);
                for (String w : warnings) plugin.getLogger().warning("config.yml: " + w);
            } catch (Exception e) {
                plugin.getLogger().warning("config.yml unreadable, using defaults: " + e);
            }
        }
        // once per server: the values of an Orbital Wither Cannon plugins/WitherCannon/config.yml (keys still at default)
        com.toprakeker.unstableweapons.weapon.wither.WitherCannon.migrate(config, plugin.getDataFolder().getParentFile(),
                plugin.getLogger());
        save();
    }

    public void save() {
        YamlConfiguration y = yaml();
        y.options().setHeader(List.of("Unstable Weapons. Edit with /oconfig and /orbital settings systems, or here and /orbital reload."));
        @SuppressWarnings("unchecked")
        Map<String, Object> global = (Map<String, Object>) config.toTree().get("global");
        ConfigurationSection g = y.createSection("global");
        global.forEach(g::set);
        ConfigurationSection s = y.createSection("systems");
        config.systems().forEach((id, settings) -> {
            ConfigurationSection sys = s.createSection(id);
            settings.toMap().forEach(sys::set);
        });
        if (!config.migrations().isEmpty()) y.set("migrations", List.copyOf(config.migrations()));
        try {
            plugin.getDataFolder().mkdirs();
            y.save(file);
        } catch (Exception e) {
            plugin.getLogger().warning("could not write config.yml: " + e);
        }
    }
}
