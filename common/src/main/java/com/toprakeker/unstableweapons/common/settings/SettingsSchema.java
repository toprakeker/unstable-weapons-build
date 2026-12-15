package com.toprakeker.unstableweapons.common.settings;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** An ordered set of {@link SettingKey}s: the global config, or one weapon system ("osc", "wolf", ...). */
public final class SettingsSchema {

    private final String id;
    private final Map<String, SettingKey> keys = new LinkedHashMap<>();
    /** Old / alternative names: alias -> key path (not listed in {@link #keys()}, no command of their own). */
    private final Map<String, String> aliases = new LinkedHashMap<>();

    public SettingsSchema(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public SettingsSchema add(SettingKey key) {
        if (keys.containsKey(key.path())) throw new IllegalArgumentException(id + ": duplicate key " + key.path());
        if (key.path().equals("list") || key.path().equals("reset")) {
            throw new IllegalArgumentException(id + ": 'list' and 'reset' are reserved sub-commands");
        }
        keys.put(key.path(), key);
        return this;
    }

    /**
     * Another name for an existing key: {@link #get} and every value read / write / override / load through the
     * alias reach the key (e.g. withercannon {@code aimRange} -> {@code range}).
     */
    public SettingsSchema alias(String alias, String path) {
        if (!keys.containsKey(path)) throw new IllegalArgumentException(id + ": alias of unknown key " + path);
        if (keys.containsKey(alias)) throw new IllegalArgumentException(id + ": alias " + alias + " is a key");
        aliases.put(alias, path);
        return this;
    }

    /** @return null when unknown (aliases resolve to their key) */
    public SettingKey get(String path) {
        SettingKey k = keys.get(path);
        if (k == null && path != null && aliases.containsKey(path)) k = keys.get(aliases.get(path));
        return k;
    }

    public Collection<SettingKey> keys() {
        return Collections.unmodifiableCollection(keys.values());
    }

    /** A fresh value set holding every default. */
    public Settings create() {
        return new Settings(this);
    }
}
