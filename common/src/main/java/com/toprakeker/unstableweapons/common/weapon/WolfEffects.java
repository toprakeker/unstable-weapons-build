package com.toprakeker.unstableweapons.common.weapon;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Wolf cannon potion effects, stored as one text setting: entries separated by ',', fields by ' ':
 * {@code minecraft:speed 3600 1 false} = effect id, duration in ticks (-1 = infinite), amplifier, hide particles.
 */
public final class WolfEffects {

    public record Effect(String id, int duration, int amplifier, boolean hideParticles) {
        public String encode() {
            return id + " " + duration + " " + amplifier + " " + hideParticles;
        }

        public String describe() {
            return id + " " + (duration < 0 ? "infinite" : duration + " ticks") + ", amplifier " + amplifier
                    + (hideParticles ? ", hidden particles" : "");
        }
    }

    /** TOS wolves: speed II and strength II for 3 min, fire resistance for 8 min. */
    public static final String DEFAULT_TEXT = "minecraft:speed 3600 1 false,minecraft:strength 3600 1 false,"
            + "minecraft:fire_resistance 9600 0 false";

    private WolfEffects() {
    }

    /** @throws IllegalArgumentException with a readable message */
    public static List<Effect> parse(String text) {
        Map<String, Effect> out = new LinkedHashMap<>();
        if (text == null || text.isBlank() || text.trim().equalsIgnoreCase("none")) return List.of();
        for (String entry : text.split(",")) {
            String e = entry.trim();
            if (e.isEmpty()) continue;
            String[] f = e.split("\\s+");
            if (f.length != 4) throw new IllegalArgumentException("Bad wolf effect '" + e + "' (use: <effect> <ticks|infinite> <amplifier> <hideParticles>)");
            Effect ef = new Effect(normaliseId(f[0]), parseDuration(f[1]), parseAmplifier(f[2]), parseBool(f[3]));
            out.put(ef.id(), ef);
        }
        return new ArrayList<>(out.values());
    }

    public static String validate(String text) {
        try {
            parse(text);
            return null;
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    public static String encode(List<Effect> effects) {
        if (effects.isEmpty()) return "none";
        List<String> parts = new ArrayList<>();
        for (Effect e : effects) parts.add(e.encode());
        return String.join(",", parts);
    }

    /** Adds or replaces the effect with the same id. */
    public static String add(String text, Effect effect) {
        List<Effect> list = new ArrayList<>(parse(text));
        list.removeIf(e -> e.id().equals(effect.id()));
        list.add(effect);
        return encode(list);
    }

    /** @return the new text, or null when the effect was not in the list */
    public static String remove(String text, String id) {
        String norm = normaliseId(id);
        List<Effect> list = new ArrayList<>(parse(text));
        if (!list.removeIf(e -> e.id().equals(norm))) return null;
        return encode(list);
    }

    public static String normaliseId(String id) {
        String s = id.trim().toLowerCase(Locale.ROOT);
        if (!s.matches("([a-z0-9_.-]+:)?[a-z0-9_./-]+")) throw new IllegalArgumentException("Bad effect id '" + id + "'");
        return s.contains(":") ? s : "minecraft:" + s;
    }

    public static int parseDuration(String s) {
        if (s.equalsIgnoreCase("infinite") || s.equals("-1")) return -1;
        try {
            int d = Integer.parseInt(s);
            if (d < 1 || d > 1_000_000) throw new IllegalArgumentException("Effect duration must be 1-1000000 ticks or infinite");
            return d;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Bad effect duration '" + s + "'");
        }
    }

    private static int parseAmplifier(String s) {
        try {
            int a = Integer.parseInt(s);
            if (a < 0 || a > 255) throw new IllegalArgumentException("Effect amplifier must be 0-255");
            return a;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Bad effect amplifier '" + s + "'");
        }
    }

    private static boolean parseBool(String s) {
        return switch (s.toLowerCase(Locale.ROOT)) {
            case "true", "yes", "on" -> true;
            case "false", "no", "off" -> false;
            default -> throw new IllegalArgumentException("hideParticles must be true or false");
        };
    }
}
