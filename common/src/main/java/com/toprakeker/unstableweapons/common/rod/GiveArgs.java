package com.toprakeker.unstableweapons.common.rod;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The free tail of {@code /orbital give <targets> <weapon> [variant] [amount] [infinite] [key=value ...]}, one greedy
 * argument parsed here so the old forms keep working ({@code give P nuke 3}, {@code give P nuke 1 nuke.size=5}).
 * <ul>
 *   <li>variant: optional first word, only for weapons with variants (WeaponVariants). A variant is never a
 *   number, never one of the infinite words and never key=value: a number is always the amount.</li>
 *   <li>amount: 1-64 (default 1).</li>
 *   <li>infinite: {@code infinite|true|yes|on} (never breaks) or {@code false|no|off|finite}.</li>
 *   <li>the rest: per-item setting overrides {@code key=value} (checked against the weapon's schema later).</li>
 * </ul>
 */
public final class GiveArgs {

    public static final int MIN_AMOUNT = 1;
    public static final int MAX_AMOUNT = 64;

    private final String variant;
    private final int amount;
    private final boolean infinite;
    private final String overrides;
    private final String error;

    private GiveArgs(String variant, int amount, boolean infinite, String overrides, String error) {
        this.variant = variant;
        this.amount = amount;
        this.infinite = infinite;
        this.overrides = overrides;
        this.error = error;
    }

    /** Canonical variant id, or null when none was given. */
    public String variant() {
        return variant;
    }

    public int amount() {
        return amount;
    }

    public boolean infinite() {
        return infinite;
    }

    /** "key=value key=value" (possibly empty). */
    public String overrides() {
        return overrides;
    }

    /** Parse error for the player, or null. */
    public String error() {
        return error;
    }

    private static GiveArgs fail(String error) {
        return new GiveArgs(null, MIN_AMOUNT, false, "", error);
    }

    /** {@code [infinite] [key=value ...]} only: the tail after the explicit amount of the stasis / victims forms. */
    public static GiveArgs parse(String text) {
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) return new GiveArgs(null, MIN_AMOUNT, false, "", null);
        String[] parts = t.split("\\s+", 2);
        Boolean inf = infiniteWord(parts[0]);
        if (inf == null) return new GiveArgs(null, MIN_AMOUNT, false, t, null);
        return new GiveArgs(null, MIN_AMOUNT, inf, parts.length > 1 ? parts[1].trim() : "", null);
    }

    /**
     * {@code [variant] [amount] [infinite] [key=value ...]} after a weapon.
     *
     * @param weaponId for error messages
     * @param variants the weapon's valid variant ids (empty = the weapon has no variants)
     */
    public static GiveArgs parse(String text, String weaponId, List<String> variants) {
        String t = text == null ? "" : text.trim();
        String[] tok = t.isEmpty() ? new String[0] : t.split("\\s+");
        int i = 0;
        String variant = null;
        if (i < tok.length && isVariantWord(tok[i])) {
            variant = WeaponVariants.resolve(variants, tok[i]);
            if (variant == null) {
                return fail(variants.isEmpty()
                        ? "Unknown argument '" + tok[i] + "': " + weaponId + " has no variants (expected [amount] [infinite] [key=value ...])"
                        : "Unknown " + weaponId + " variant '" + tok[i] + "'! Use one of: " + String.join(", ", variants));
            }
            i++;
        }
        int amount = MIN_AMOUNT;
        if (i < tok.length && isInteger(tok[i])) {
            long n;
            try {
                n = Long.parseLong(tok[i]);
            } catch (NumberFormatException e) {
                n = Long.MAX_VALUE;
            }
            if (n < MIN_AMOUNT || n > MAX_AMOUNT) {
                return fail("Amount must be between " + MIN_AMOUNT + " and " + MAX_AMOUNT + ", got " + tok[i]);
            }
            amount = (int) n;
            i++;
        }
        boolean infinite = false;
        if (i < tok.length && infiniteWord(tok[i]) != null) {
            infinite = infiniteWord(tok[i]);
            i++;
        }
        List<String> rest = new ArrayList<>();
        for (; i < tok.length; i++) {
            if (tok[i].indexOf('=') <= 0) {
                return fail("Expected key=value, got '" + tok[i] + "' (order: [variant] [amount] [infinite] [key=value ...])");
            }
            rest.add(tok[i]);
        }
        return new GiveArgs(variant, amount, infinite, String.join(" ", rest), null);
    }

    /** Tab completion: where the word being typed starts (index into the typed tail) and its candidates. */
    public record Suggest(int start, List<String> options) {
    }

    /**
     * Tab completion of the tail typed so far.
     *
     * @param variants the weapon's variant ids (may be empty)
     * @param keys     the weapon system's setting keys (offered as "key=")
     */
    public static Suggest suggest(String typed, List<String> variants, List<String> keys) {
        String s = typed == null ? "" : typed;
        int start = s.length();
        while (start > 0 && !Character.isWhitespace(s.charAt(start - 1))) start--;
        String before = s.substring(0, start).trim();
        String[] prev = before.isEmpty() ? new String[0] : before.split("\\s+");
        boolean hasVariant = false, hasAmount = false, hasInf = false, hasKv = false;
        List<String> usedKeys = new ArrayList<>();
        for (String p : prev) {
            if (p.indexOf('=') > 0) {
                hasKv = true;
                usedKeys.add(p.substring(0, p.indexOf('=')));
            } else if (isInteger(p)) {
                hasAmount = true;
            } else if (infiniteWord(p) != null) {
                hasInf = true;
            } else {
                hasVariant = true;
            }
        }
        List<String> out = new ArrayList<>();
        if (!hasVariant && !hasAmount && !hasInf && !hasKv) out.addAll(variants);
        if (!hasAmount && !hasInf && !hasKv) out.add("1");
        if (!hasInf && !hasKv) out.add("infinite");
        for (String k : keys) if (!usedKeys.contains(k)) out.add(k + "=");
        String cur = s.substring(start).toLowerCase(Locale.ROOT);
        List<String> filtered = new ArrayList<>();
        for (String o : out) if (o.toLowerCase(Locale.ROOT).startsWith(cur)) filtered.add(o);
        return new Suggest(start, filtered);
    }

    private static boolean isVariantWord(String w) {
        return !isInteger(w) && infiniteWord(w) == null && w.indexOf('=') < 0;
    }

    static boolean isInteger(String w) {
        return w.matches("[+-]?\\d+");
    }

    private static Boolean infiniteWord(String w) {
        return switch (w.toLowerCase(Locale.ROOT)) {
            case "infinite", "true", "yes", "on" -> Boolean.TRUE;
            case "false", "no", "off", "finite" -> Boolean.FALSE;
            default -> null;
        };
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
