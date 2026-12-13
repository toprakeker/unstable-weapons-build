package com.toprakeker.unstableweapons.common.settings;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** An ordered set of {@link SettingKey}s: the global config, or one weapon system ("osc", "wolf", ...). */
public final class SettingsSchema {

    private final String id;
    private final Map<String, SettingKey> keys = new LinkedHashMap<>();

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

    /** @return null when unknown */
    public SettingKey get(String path) {
        return keys.get(path);
    }

    public Collection<SettingKey> keys() {
        return Collections.unmodifiableCollection(keys.values());
    }

    /** A fresh value set holding every default. */
    public Settings create() {
        return new Settings(this);
    }
}
