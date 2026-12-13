package com.toprakeker.unstableweapons.common.pattern;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Ordered id -> entry map. The first registered entry is the default ("default" for every built-in registry).
 * New nuke / stab / wither types plug in with one {@link #register} call in {@link Patterns}.
 */
public final class PatternRegistry<T extends Identified> {

    private final String what;
    private final Map<String, T> entries = new LinkedHashMap<>();

    public PatternRegistry(String what) {
        this.what = what;
    }

    public T register(T entry) {
        String id = entry.id().toLowerCase(Locale.ROOT);
        if (entries.containsKey(id)) throw new IllegalArgumentException(what + " '" + id + "' registered twice");
        entries.put(id, entry);
        return entry;
    }

    /** @return null when unknown */
    public T get(String id) {
        return id == null ? null : entries.get(id.toLowerCase(Locale.ROOT));
    }

    /** The entry with this id, or the default (first registered) one. */
    public T getOrDefault(String id) {
        T t = get(id);
        return t != null ? t : defaultEntry();
    }

    public T defaultEntry() {
        return entries.values().iterator().next();
    }

    public List<String> ids() {
        return Collections.unmodifiableList(new ArrayList<>(entries.keySet()));
    }

    public String what() {
        return what;
    }
}
