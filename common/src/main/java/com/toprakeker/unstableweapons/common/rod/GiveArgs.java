package com.toprakeker.unstableweapons.common.rod;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The free tail of {@code /orbital give <targets> <type> [amount] [infinite] [key=value ...]}: an optional first
 * word {@code infinite|true|false} (true / infinite = the item never breaks), then per-item setting overrides.
 * Kept as one greedy argument so the older form {@code give P nuke 1 nuke.size=5} still parses.
 */
public final class GiveArgs {

    private final boolean infinite;
    private final String overrides;

    private GiveArgs(boolean infinite, String overrides) {
        this.infinite = infinite;
        this.overrides = overrides;
    }

    public boolean infinite() {
        return infinite;
    }

    /** "key=value key=value" (possibly empty). */
    public String overrides() {
        return overrides;
    }

    public static GiveArgs parse(String text) {
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) return new GiveArgs(false, "");
        String[] parts = t.split("\\s+", 2);
        String first = parts[0].toLowerCase(Locale.ROOT);
        Boolean inf = switch (first) {
            case "infinite", "true", "yes", "on" -> Boolean.TRUE;
            case "false", "no", "off", "finite" -> Boolean.FALSE;
            default -> null;
        };
        if (inf == null) return new GiveArgs(false, t);
        return new GiveArgs(inf, parts.length > 1 ? parts[1].trim() : "");
    }

    /** Splits "a=1 b=2" into a map (no validation). @return error or null */
    public static String split(String text, Map<String, String> out) {
        if (text == null || text.isBlank()) return null;
        for (String pair : text.trim().split("\\s+")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) return "Expected key=value, got '" + pair + "'";
            out.put(pair.substring(0, eq), pair.substring(eq + 1));
        }
        return null;
    }

    public static Map<String, String> splitOrEmpty(String text) {
        Map<String, String> m = new LinkedHashMap<>();
        split(text, m);
        return m;
    }
}
