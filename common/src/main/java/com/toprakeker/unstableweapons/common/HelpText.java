package com.toprakeker.unstableweapons.common;

import com.toprakeker.unstableweapons.common.rod.WeaponVariants;
import com.toprakeker.unstableweapons.common.settings.SettingKey;
import com.toprakeker.unstableweapons.common.settings.SettingsSchema;
import com.toprakeker.unstableweapons.common.weapon.Category;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * The /orbital help pages as platform-neutral lines of coloured segments; Fabric turns them into Text, Paper into
 * Adventure components. A segment with {@code suggest} puts that command into the chat box when clicked.
 * Pages stay at most {@link #MAX_LINES} lines.
 */
public final class HelpText {

    public static final int MAX_LINES = 15;
    public static final int PAGES = 2;

    /** One coloured piece of a line. color = Minecraft colour name (gold, yellow, aqua, gray, ...). */
    public record Seg(String text, String color, String suggest, String hover) {
        public static Seg of(String text, String color) {
            return new Seg(text, color, null, null);
        }

        public static Seg cmd(String command, String color) {
            return new Seg(command, color, command, "Click to put it in the chat box");
        }
    }

    public record Line(List<Seg> segs) {
        public static Line of(Seg... s) {
            return new Line(List.of(s));
        }

        public String plain() {
            StringBuilder b = new StringBuilder();
            for (Seg s : segs) b.append(s.text());
            return b.toString();
        }
    }

    /** What the reader may use: admin = op, user = op / trusted / timed grant (may give, link, use rods). */
    public record Viewer(String name, boolean admin, boolean user) {
    }

    /** The only page a player without /orbital rights gets. */
    public static List<Line> guest() {
        List<Line> out = new ArrayList<>();
        out.add(header("help", 0));
        out.add(Line.of(Seg.of("Weapons and tools are handed out by an operator.", "white")));
        out.add(Line.of(Seg.of("Menu (your armed rods, this help): ", "yellow"), Seg.cmd("/orbital", "aqua")));
        out.add(Line.of(Seg.of("Rods: ", "yellow"), Seg.of("cast while looking at the target, use again to fire; the rod breaks.", "white")));
        out.add(Line.of(Seg.of("You can use: ", "yellow"), Seg.cmd("/orbital recipes", "aqua"), Seg.of(" | ", "gray"),
                Seg.cmd("/orbital craft nuke", "aqua"), Seg.of(" | ", "gray"), Seg.cmd("/orbital craft stab", "aqua")));
        return out;
    }

    private HelpText() {
    }

    /** Give example per weapon id (the variant weapons show a non-default variant). */
    public static String giveExample(String weaponId) {
        return switch (weaponId.toLowerCase(Locale.ROOT)) {
            case "nuke" -> "nuke rings";
            case "stab" -> "stab star 3";
            case "wither" -> "wither scatter";
            case "boss" -> "boss warden";
            case "resonator" -> "resonator 1 pulses=4";
            case "airdefense" -> "airdefense 1 rate=500";
            case "stasis" -> "stasis ~ ~ ~";
            case "stasistotem" -> "stasisTotem ~ ~ ~";
            case "thorns" -> "thorns <victim>";
            case "nulltotem" -> "nullTotem <victim>";
            default -> weaponId;
        };
    }

    /** The ids of one category, weapons / tools in picker order. */
    static List<String> byCategory(List<String> ids, Category cat) {
        List<String> out = new ArrayList<>();
        for (String id : cat == Category.WEAPON ? Category.WEAPONS : Category.TOOLS) {
            for (String x : ids) if (x.equalsIgnoreCase(id)) out.add(x);
        }
        for (String x : ids) if (!Category.known(x) && Category.of(x) == cat) out.add(x);
        return out;
    }

    private static String who(Viewer v) {
        return v.name() == null || v.name().isEmpty() ? "<player>" : v.name();
    }

    private static Line header(String title, int page) {
        return Line.of(Seg.of("== Unstable Weapons: ", "gold"), Seg.of(title, "yellow"),
                Seg.of(page > 0 ? " (" + page + "/" + PAGES + ") ==" : " ==", "gold"));
    }

    private static Line footer(int page) {
        if (page < PAGES) {
            return Line.of(Seg.of("More: ", "gray"), Seg.cmd("/orbital help " + (page + 1), "aqua"),
                    Seg.of("   details: ", "gray"), Seg.cmd("/orbital help <weapon|tool>", "aqua"),
                    Seg.of("   menu: ", "gray"), Seg.cmd("/orbital", "aqua"));
        }
        return Line.of(Seg.of("Back: ", "gray"), Seg.cmd("/orbital help 1", "aqua"),
                Seg.of("   details: ", "gray"), Seg.cmd("/orbital help <weapon|tool>", "aqua"),
                Seg.of("   menu: ", "gray"), Seg.cmd("/orbital", "aqua"));
    }

    /** Page 1: getting weapons and tools (one section each); page 2: using rods, weapons + variants, tools, key commands. */
    public static List<Line> page(int page, List<String> weaponIds, Viewer v) {
        if (!v.user() && !v.admin()) return guest();
        int p = Math.max(1, Math.min(PAGES, page));
        List<Line> out = new ArrayList<>();
        if (p == 1) {
            out.add(header("help", 1));
            out.add(Line.of(Seg.of("Get one: ", "yellow"),
                    Seg.cmd("/orbital give <player> <weapon|tool> [variant] [amount]", "aqua")));
            List<String> weapons = byCategory(weaponIds, Category.WEAPON), tools = byCategory(weaponIds, Category.TOOL);
            int sections = (weapons.isEmpty() ? 0 : 1) + (tools.isEmpty() ? 0 : 1);
            int room = MAX_LINES - 3 - sections; // header, syntax line, footer, one title per section
            // one example per line; two per line once they no longer fit
            int perLine = weapons.size() + tools.size() > room ? 2 : 1;
            for (Category cat : Category.values()) {
                List<String> ids = cat == Category.WEAPON ? weapons : tools;
                if (ids.isEmpty() || out.size() >= MAX_LINES - 2) continue;
                out.add(Line.of(Seg.of(cat.title() + ":", "yellow")));
                List<Seg> segs = new ArrayList<>();
                for (int i = 0; i < ids.size() && out.size() < MAX_LINES - 1; i++) {
                    String ex = "/orbital give " + who(v) + " " + giveExample(ids.get(i));
                    segs.add(Seg.of(segs.isEmpty() ? "  " : "  |  ", "gray"));
                    segs.add(Seg.cmd(ex, "white"));
                    if (segs.size() / 2 == perLine || i == ids.size() - 1) {
                        out.add(new Line(new ArrayList<>(segs)));
                        segs.clear();
                    }
                }
            }
            out.add(footer(1));
            return out;
        }
        out.add(header("using rods", 2));
        out.add(Line.of(Seg.of("1. ", "gold"), Seg.of("Cast the rod while looking at the target block.", "white")));
        out.add(Line.of(Seg.of("2. ", "gold"), Seg.of("Use it again (reel) to fire there; the rod breaks.", "white")));
        out.add(Line.of(Seg.of("3. ", "gold"), Seg.of("Arm several rods at once, fire them in any order.", "white")));
        List<String> plain = new ArrayList<>();
        for (String id : byCategory(weaponIds, Category.WEAPON)) if (WeaponVariants.ids(id).isEmpty()) plain.add(id);
        out.add(Line.of(Seg.of("Weapons: ", "yellow"), Seg.of(String.join(", ", plain), "white"),
                Seg.of(plain.isEmpty() ? "with variants:" : ", with variants:", "yellow")));
        for (String id : byCategory(weaponIds, Category.WEAPON)) {
            List<String> vs = WeaponVariants.ids(id);
            if (vs.isEmpty()) continue;
            List<Seg> segs = new ArrayList<>();
            segs.add(new Seg("  " + id + ": ", "gold", "/orbital help " + id, "Click for " + id + " details"));
            for (int i = 0; i < vs.size(); i++) {
                segs.add(new Seg(vs.get(i), "aqua", "/orbital give " + who(v) + " " + id + " " + vs.get(i),
                        "Click to give a " + id + " " + vs.get(i)));
                if (i < vs.size() - 1) segs.add(Seg.of(", ", "gray"));
            }
            out.add(new Line(segs));
        }
        List<String> tools = byCategory(weaponIds, Category.TOOL);
        if (!tools.isEmpty()) out.add(Line.of(Seg.of("Tools: ", "yellow"), Seg.of(String.join(", ", tools), "white")));
        out.add(Line.of(Seg.of("Commands:", "yellow")));
        if (v.admin()) {
            out.add(Line.of(Seg.of("  ", "gray"), Seg.cmd("/orbital strike <pos> <weapon> [variant]", "aqua")));
            out.add(Line.of(Seg.of("  ", "gray"), Seg.cmd("/oconfig rod unstable", "aqua"), Seg.of(" | ", "gray"),
                    Seg.cmd("/oconfig rod vanilla", "aqua"), Seg.of(" | ", "gray"), Seg.cmd("/oconfig list", "aqua")));
            out.add(Line.of(Seg.of("  ", "gray"), Seg.cmd("/orbital rods list", "aqua"), Seg.of(" | ", "gray"),
                    Seg.cmd("/orbital rods clear", "aqua")));
        } else {
            out.add(Line.of(Seg.of("  ", "gray"), Seg.cmd("/orbital strike crosshair <weapon> [variant]", "aqua")));
            out.add(Line.of(Seg.of("  ", "gray"), Seg.cmd("/orbital rods list", "aqua")));
        }
        out.add(footer(2));
        return trim(out);
    }

    /**
     * {@code /orbital help <weapon>}: variants (click = give), the give syntax and the weapon's main settings with
     * their current values.
     *
     * @param schema  the weapon's settings system
     * @param current current value of a key as text
     */
    public static List<Line> weapon(String weaponId, String displayName, SettingsSchema schema,
                                    Function<String, String> current, Viewer v) {
        List<Line> out = new ArrayList<>();
        out.add(header(weaponId + " (" + displayName + ", " + Category.of(weaponId).noun() + ")", 0));
        List<String> vs = WeaponVariants.ids(weaponId);
        if (vs.isEmpty()) {
            out.add(Line.of(Seg.of("No variants. ", "gray"),
                    Seg.cmd("/orbital give " + who(v) + " " + giveExample(weaponId), "aqua")));
        } else {
            List<Seg> segs = new ArrayList<>();
            segs.add(Seg.of("Variants: ", "yellow"));
            for (int i = 0; i < vs.size(); i++) {
                segs.add(new Seg(vs.get(i), "aqua", "/orbital give " + who(v) + " " + weaponId + " " + vs.get(i),
                        "Click to give a " + weaponId + " " + vs.get(i)));
                if (i < vs.size() - 1) segs.add(Seg.of(", ", "gray"));
            }
            out.add(new Line(segs));
            out.add(Line.of(Seg.of("Give: ", "yellow"),
                    Seg.cmd("/orbital give " + who(v) + " " + weaponId + " <variant> [amount]", "aqua")));
        }
        if (schema != null) {
            out.add(Line.of(Seg.of("Settings (", "yellow"), Seg.of("/orbital settings systems " + schema.id(), "gray"),
                    Seg.of("):", "yellow")));
            List<SettingKey> keys = mainKeys(weaponId, schema);
            int room = MAX_LINES - out.size() - 1;
            int shown = 0;
            for (SettingKey k : keys) {
                if (shown >= room) break;
                String cmd = "/orbital settings systems " + schema.id() + " " + k.path().replace('.', ' ') + " ";
                String val = current == null ? null : current.apply(k.path());
                out.add(Line.of(new Seg("  " + k.path(), "aqua", cmd, "Click to change " + k.path()),
                        Seg.of(val == null ? "" : " = " + val, "white"), Seg.of(" - " + k.description(), "gray")));
                shown++;
            }
            if (shown < keys.size()) {
                out.add(Line.of(Seg.of("  ... " + (keys.size() - shown) + " more: ", "gray"),
                        Seg.cmd("/orbital settings systems " + schema.id() + " list", "aqua")));
            }
        }
        return trim(out);
    }

    /** The keys that belong to a weapon: osc is shared by nuke and stab, each sees its own prefix. */
    static List<SettingKey> mainKeys(String weaponId, SettingsSchema schema) {
        List<SettingKey> out = new ArrayList<>();
        String id = weaponId.toLowerCase(Locale.ROOT);
        for (SettingKey k : schema.keys()) {
            String p = k.path();
            if (id.equals("nuke") && !(p.startsWith("nuke.") || p.equals("durability"))) continue;
            if (id.equals("stab") && !(p.startsWith("stab.") || p.equals("durability"))) continue;
            out.add(k);
        }
        // the variant key first, durability last
        String vk = WeaponVariants.key(id);
        out.sort((a, b) -> Integer.compare(rank(a.path(), vk), rank(b.path(), vk)));
        return out;
    }

    private static int rank(String path, String variantKey) {
        if (path.equals(variantKey)) return 0;
        if (path.equals("durability")) return 2;
        return 1;
    }

    private static List<Line> trim(List<Line> lines) {
        return lines.size() <= MAX_LINES ? lines : new ArrayList<>(lines.subList(0, MAX_LINES));
    }
}
