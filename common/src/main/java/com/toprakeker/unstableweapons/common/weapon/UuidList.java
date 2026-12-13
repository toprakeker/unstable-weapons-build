package com.toprakeker.unstableweapons.common.weapon;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Comma separated uuid lists (thorns targets, null totem tags) with optional names: "uuid=name,uuid=name". */
public final class UuidList {

    public record Entry(UUID id, String name) {
    }

    private UuidList() {
    }

    public static List<Entry> parse(String s) {
        List<Entry> out = new ArrayList<>();
        Set<UUID> seen = new LinkedHashSet<>();
        if (s == null || s.isBlank()) return out;
        for (String part : s.split(",")) {
            String p = part.trim();
            if (p.isEmpty()) continue;
            int eq = p.indexOf('=');
            String id = eq < 0 ? p : p.substring(0, eq);
            String name = eq < 0 ? "" : p.substring(eq + 1);
            try {
                UUID u = UUID.fromString(id);
                if (seen.add(u)) out.add(new Entry(u, name));
            } catch (IllegalArgumentException ignored) {
                // skip garbage
            }
        }
        return out;
    }

    public static String encode(List<Entry> entries) {
        List<String> parts = new ArrayList<>();
        for (Entry e : entries) parts.add(e.id() + (e.name() == null || e.name().isEmpty() ? "" : "=" + e.name().replace(",", "").replace("=", "")));
        return String.join(",", parts);
    }

    /** @return the new text; {@code added[0]} tells whether the id was new */
    public static String add(String s, UUID id, String name, boolean[] added) {
        List<Entry> list = parse(s);
        boolean isNew = list.stream().noneMatch(e -> e.id().equals(id));
        if (isNew) list.add(new Entry(id, name));
        if (added != null && added.length > 0) added[0] = isNew;
        return encode(list);
    }

    public static String remove(String s, UUID id, boolean[] removed) {
        List<Entry> list = parse(s);
        boolean r = list.removeIf(e -> e.id().equals(id));
        if (removed != null && removed.length > 0) removed[0] = r;
        return encode(list);
    }
}
