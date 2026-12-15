package com.toprakeker.unstableweapons.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.toprakeker.unstableweapons.UnstableWeapons;
import com.toprakeker.unstableweapons.common.ArsenalIds;
import com.toprakeker.unstableweapons.common.config.ArsenalConfig;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/** config/unstableweapons.json: the {@link ArsenalConfig} tree as pretty JSON. Missing keys keep defaults. */
public final class ConfigFile {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path path;
    private final ArsenalConfig config = new ArsenalConfig();

    public ConfigFile() {
        this(FabricLoader.getInstance().getConfigDir().resolve(ArsenalIds.MOD_ID + ".json"));
    }

    public ConfigFile(Path path) {
        this.path = path;
    }

    public ArsenalConfig config() {
        return config;
    }

    /** Reads the file (if any), logs what was ignored, writes the complete file back. */
    public void load() {
        config.resetAll();
        if (Files.exists(path)) {
            try (Reader r = Files.newBufferedReader(path)) {
                Map<String, Object> tree = GSON.fromJson(r, new TypeToken<Map<String, Object>>() { }.getType());
                for (String w : config.fromTree(tree)) UnstableWeapons.LOG.warn("{}: {}", path.getFileName(), w);
            } catch (IOException | RuntimeException e) {
                UnstableWeapons.LOG.warn("{} unreadable, using defaults: {}", path.getFileName(), e.toString());
            }
        }
        // once per server: the values of an Orbital Wither Cannon config/withercannon.json (keys still at default)
        com.toprakeker.unstableweapons.weapon.wither.WitherCannon.migrate(config);
        save();
    }

    public void save() {
        try {
            Files.createDirectories(path.getParent());
            try (Writer w = Files.newBufferedWriter(path)) {
                GSON.toJson(config.toTree(), w);
            }
        } catch (IOException e) {
            UnstableWeapons.LOG.warn("could not write {}: {}", path.getFileName(), e.toString());
        }
    }
}
