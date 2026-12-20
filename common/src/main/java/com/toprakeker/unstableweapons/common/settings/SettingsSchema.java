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
    /** Named value groups ({@code /... preset <name>}, menu buttons, give override {@code preset=<name>}). */
    private final Map<String, Preset> presets = new LinkedHashMap<>();

    /**
     * A named group of values. {@code values} are raw strings validated by their keys when the schema is built.
     *
     * @param label   button name ("Heavy")
     * @param item    menu icon item id
     * @param summary one line for the tooltip / chat
     */
    public record Preset(String name, String label, String item, String summary, Map<String, String> values) {
    }

    public SettingsSchema(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public SettingsSchema add(SettingKey key) {
        if (keys.containsKey(key.path())) throw new IllegalArgumentException(id + ": duplicate key " + key.path());
        if (key.path().equals("list") || key.path().equals("reset") || key.path().equals("preset")) {
            throw new IllegalArgumentException(id + ": 'list', 'reset' and 'preset' are reserved sub-commands");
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

    /** Adds a preset; every value must be valid for its key (checked here, so a typo fails at startup). */
    public SettingsSchema preset(String name, String label, String item, String summary, Map<String, String> values) {
        if (presets.containsKey(name)) throw new IllegalArgumentException(id + ": duplicate preset " + name);
        Map<String, String> v = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : values.entrySet()) {
            SettingKey k = get(e.getKey());
            if (k == null) throw new IllegalArgumentException(id + ": preset " + name + " sets unknown key " + e.getKey());
            k.parse(e.getValue()); // throws on a bad value
            v.put(k.path(), e.getValue());
        }
        presets.put(name, new Preset(name, label, item, summary, Collections.unmodifiableMap(v)));
        return this;
    }

    public Collection<Preset> presets() {
        return Collections.unmodifiableCollection(presets.values());
    }

    /** Preset by name, case-insensitive; null when unknown. */
    public Preset preset(String name) {
        if (name == null) return null;
        for (Preset p : presets.values()) if (p.name().equalsIgnoreCase(name)) return p;
        return null;
    }

    /** Is this the given preset's group exactly (every value of the preset equal)? */
    public boolean matches(Preset p, Settings s) {
        for (Map.Entry<String, String> e : p.values().entrySet()) {
            SettingKey k = get(e.getKey());
            if (!String.valueOf(k.parse(e.getValue())).equals(String.valueOf(s.get(e.getKey())))) return false;
        }
        return true;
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
