package com.toprakeker.unstableweapons.common.menu;

import com.toprakeker.unstableweapons.common.airdefense.AirDefenseSettings;
import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.menu.MenuHost.GiveOrder;
import com.toprakeker.unstableweapons.common.menu.MenuHost.PlayerRef;
import com.toprakeker.unstableweapons.common.menu.MenuHost.Result;
import com.toprakeker.unstableweapons.common.menu.MenuHost.Spot;
import com.toprakeker.unstableweapons.common.pattern.NukePattern;
import com.toprakeker.unstableweapons.common.resonator.ResonatorSettings;
import com.toprakeker.unstableweapons.common.rod.ArmedRod;
import com.toprakeker.unstableweapons.common.rod.WeaponVariants;
import com.toprakeker.unstableweapons.common.settings.SettingKey;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.settings.SettingsSchema;
import com.toprakeker.unstableweapons.common.weapon.Category;
import com.toprakeker.unstableweapons.common.weapon.MagazineEntry;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One player's open menu: which page is shown and what the player picked so far. Builds {@link Page}s (one layout
 * definition for Fabric and Paper) and runs clicks against the {@link MenuHost}.
 * <pre>
 * Main menu ── Get weapons / Get tools ── variant (nuke, stab, wither, boss) ── amount / size / infinite ── Give
 *          │                                                      └─ victims (thorns, null totem), spot (stasis)
 *          ├── My rods (fire / disarm / disarm all)
 *          ├── Magazine (fire all / in sequence / clear)
 *          ├── Weapon settings / Tool settings ── one page per system (Category.ofSystem), from ArsenalSchemas.SYSTEMS
 *          ├── Server options (ops) ── ArsenalSchemas.GLOBAL + osc multi-dimensional ── Immortal players
 *          └── Help
 * </pre>
 * Visibility: everyone sees My rods and Help; Get weapons, Magazine and Weapon settings need /orbital rights
 * ({@link MenuHost#canUse}, like the commands); Server options need op. A page the viewer may no longer see falls
 * back to the main menu.
 */
public final class MenuSession {

    public enum View { MAIN, WEAPONS, TOOLS, VARIANTS, ORDER, VICTIMS, SYSTEMS, TOOL_SYSTEMS, KEYS, SERVER, IMMORTAL, RODS, MAGAZINE, HELP }

    public static final int[] AMOUNTS = {1, 5, 10, 16};
    /** Entries per page on list pages (5 rows; the 6th row holds the buttons). */
    public static final int PER_PAGE = 45;

    /** Order of the most used server options; the other global keys follow in declaration order. */
    static final List<String> SERVER_FIRST = List.of("rod", "performanceMode", "orbitalOwnership", "messages.proximity",
            "messages.proximity.range", "death.sound", "death.kick", "pearl.disappear", "osc:multi-dimensional",
            "totemStasis");

    /** The help page text (also printed by the tests). */
    public static final List<String> HELP_LINES = List.of(
            "1. Get a rod from 'Get weapons' or 'Get tools'.",
            "2. Look at the target block.",
            "3. Right click: the rod is cast and armed.",
            "4. Right click again: it fires there.",
            "5. The rod breaks after its shot (infinite ones never do).");

    private final MenuHost host;
    private View view = View.MAIN;
    private int pageNo;
    private Page last;
    private boolean closed;

    private String weapon;
    private String variant;
    private int amount = 1;
    private boolean infinite;
    private Integer size;
    /** Wither cannon per-rod radius / salvos (Wither Cannon 1.0.8 {@code give [radius] [shots]}); null = server setting. */
    private Integer witherRadius;
    private Integer witherShots;
    /** Sonic Resonator per-rod radius / pulses ({@code radius=N pulses=N}); null = server setting. */
    private Integer resRadius;
    private Integer resPulses;
    /** Air Defense per-rod preset ({@code preset=heavy}); null = the server settings. */
    private String adPreset;
    private final Map<String, String> victims = new LinkedHashMap<>();
    private Spot spot = Spot.HERE;
    private String system;
    /** The settings list a system page goes back to (weapon or tool settings). */
    private View systemsView = View.SYSTEMS;

    public MenuSession(MenuHost host) {
        this.host = host;
    }

    public MenuHost host() {
        return host;
    }

    public View view() {
        return view;
    }

    public boolean closed() {
        return closed;
    }

    /** The menu was closed by the player / platform: later clicks do nothing. */
    public void markClosed() {
        closed = true;
    }

    /** The page as it is now (rebuilt every call; the platform renders it). */
    public Page page() {
        last = build();
        return last;
    }

    /** The page last returned by {@link #page()} (clicks are matched against what the player saw). */
    public Page last() {
        return last;
    }

    /** Opens a view directly (tests, debug). */
    public void open(View v) {
        go(v);
    }

    /**
     * A click on a slot of the menu (slot index inside the menu; clicks into the player's own inventory are not
     * passed in). The caller re-renders {@link #page()} afterwards unless {@link #closed()}.
     */
    public void click(int slot, Click c) {
        if (closed || c == null || c == Click.OTHER) return;
        Page p = last != null ? last : page();
        Page.Button b = p.at(slot);
        if (b == null || b.action() == null) return;
        b.action().run(c);
    }

    private void go(View v) {
        view = v;
        pageNo = 0;
    }

    private void close() {
        closed = true;
        host.close();
    }

    private boolean allowed(View v) {
        return switch (v) {
            case MAIN, RODS, HELP -> true;
            case SERVER, IMMORTAL -> host.isAdmin();
            default -> host.canUse();
        };
    }

    private Page build() {
        if (!allowed(view)) go(View.MAIN);
        if ((view == View.VARIANTS || view == View.ORDER || view == View.VICTIMS) && weapon == null) go(View.WEAPONS);
        if (view == View.KEYS && (system == null || host.system(system) == null)) go(View.SYSTEMS);
        if (view == View.KEYS) systemsView = Category.ofSystem(system) == Category.TOOL ? View.TOOL_SYSTEMS : View.SYSTEMS;
        return switch (view) {
            case MAIN -> main();
            case WEAPONS -> weapons(Category.WEAPON);
            case TOOLS -> weapons(Category.TOOL);
            case VARIANTS -> variants();
            case ORDER -> order();
            case VICTIMS -> victims();
            case SYSTEMS -> systems(Category.WEAPON);
            case TOOL_SYSTEMS -> systems(Category.TOOL);
            case KEYS -> keys("keys", SettingLabels.systemName(system) + " settings", systemEntries(), systemsView);
            case SERVER -> keys("server", "Server options", serverEntries(), View.MAIN);
            case IMMORTAL -> immortal();
            case RODS -> rods();
            case MAGAZINE -> magazine();
            case HELP -> help();
        };
    }

    // ------------------------------------------------------------------ shared buttons

    private static Icon backIcon(String to) {
        return Icon.of("minecraft:arrow", "Back").color("yellow").lore("Back to " + to);
    }

    private void back(Page p, int slot, View to, String toName) {
        p.set(slot, backIcon(toName), c -> go(to));
    }

    private void closeButton(Page p, int slot) {
        p.set(slot, Icon.of("minecraft:barrier", "Close").color("red"), c -> close());
    }

    /** Previous / next page arrows of a list with {@code total} entries. */
    private void pager(Page p, int total) {
        int pages = Math.max(1, (total + PER_PAGE - 1) / PER_PAGE);
        if (pageNo >= pages) pageNo = pages - 1;
        if (pageNo > 0) {
            p.set(48, Icon.of("minecraft:spectral_arrow", "Previous page").color("yellow")
                    .lore("Page " + pageNo + " of " + pages), c -> pageNo--);
        }
        if (pageNo < pages - 1) {
            p.set(50, Icon.of("minecraft:spectral_arrow", "Next page").color("yellow")
                    .lore("Page " + (pageNo + 2) + " of " + pages), c -> pageNo++);
        }
    }

    /** Columns used for n buttons in one row of 9, spread evenly. */
    static int[] spread(int n) {
        return switch (n) {
            case 1 -> new int[] {4};
            case 2 -> new int[] {3, 5};
            case 3 -> new int[] {2, 4, 6};
            case 4 -> new int[] {1, 3, 5, 7};
            case 5 -> new int[] {0, 2, 4, 6, 8};
            case 6 -> new int[] {1, 2, 3, 5, 6, 7};
            case 7 -> new int[] {1, 2, 3, 4, 5, 6, 7};
            default -> new int[] {0, 1, 2, 3, 5, 6, 7, 8};
        };
    }

    /** Inner slots of a bordered grid (rows 1..rows-2, columns 1..7). */
    static List<Integer> grid(int rows) {
        List<Integer> out = new ArrayList<>();
        for (int r = 1; r < rows - 1; r++) for (int c = 1; c <= 7; c++) out.add(r * 9 + c);
        return out;
    }

    static int gridRows(int n) {
        return Math.min(6, Math.max(3, (n + 6) / 7 + 2));
    }

    // ------------------------------------------------------------------ main

    private Page main() {
        Page p = new Page("main", "Unstable Weapons", 3);
        record Entry(Icon icon, Page.Action action) {
        }
        List<Entry> e = new ArrayList<>();
        if (host.canUse()) {
            e.add(new Entry(Icon.of("minecraft:fishing_rod", "Get weapons").color("gold")
                    .lore("Strikes that hurt or wreck the target:").lore("pick a weapon, a variant and how many.")
                    .lore("Click to open", "yellow"), c -> go(View.WEAPONS)));
            e.add(new Entry(Icon.of("minecraft:lead", "Get tools").color("gold")
                    .lore("Teleports, hooks, totems, magazines:").lore("pick a tool and how many.")
                    .lore("Click to open", "yellow"), c -> go(View.TOOLS)));
        }
        e.add(new Entry(Icon.of("minecraft:compass", "My rods").color("gold")
                .lore("Your armed rods: fire or disarm them.").lore("Click to open", "yellow"), c -> go(View.RODS)));
        if (host.canUse()) {
            e.add(new Entry(Icon.of("minecraft:chest", "Magazine").color("gold")
                    .lore("Your queued strikes: fire or clear them.").lore("Click to open", "yellow"), c -> go(View.MAGAZINE)));
            e.add(new Entry(Icon.of("minecraft:comparator", "Weapon settings").color("gold")
                    .lore("Change how each weapon works.").lore("Click to open", "yellow"), c -> go(View.SYSTEMS)));
            e.add(new Entry(Icon.of("minecraft:repeater", "Tool settings").color("gold")
                    .lore("Change how each tool works.").lore("Click to open", "yellow"), c -> go(View.TOOL_SYSTEMS)));
        }
        if (host.isAdmin()) {
            e.add(new Entry(Icon.of("minecraft:command_block", "Server options").color("gold")
                    .lore("Rules for the whole server (ops only).").lore("Click to open", "yellow"), c -> go(View.SERVER)));
        }
        e.add(new Entry(Icon.of("minecraft:book", "Help").color("gold")
                .lore("How the rods work, in 5 lines.").lore("Click to open", "yellow"), c -> go(View.HELP)));
        int[] cols = spread(e.size());
        for (int i = 0; i < e.size(); i++) p.set(9 + cols[i], e.get(i).icon(), e.get(i).action());
        closeButton(p, 22);
        return p;
    }

    // ------------------------------------------------------------------ get weapons

    /** Get weapons / Get tools: one icon per weapon (or tool) of that category. */
    private Page weapons(Category cat) {
        List<String> ids = MenuWeapons.ordered(host.weaponIds(), cat);
        int rows = gridRows(ids.size() + 0);
        Page p = new Page(cat.plural(), "Get " + cat.plural(), rows);
        List<Integer> slots = grid(rows);
        for (int i = 0; i < ids.size() && i < slots.size(); i++) {
            String id = ids.get(i);
            boolean variants = !WeaponVariants.ids(id).isEmpty();
            Icon icon = Icon.of(MenuWeapons.item(id), MenuWeapons.name(id, host.weaponName(id))).color("gold")
                    .wrap(MenuWeapons.description(id), "gray").wrap(MenuWeapons.howTo(id), "dark_gray")
                    .lore(variants ? "Click: choose a variant" : "Click: choose how many", "yellow");
            p.set(slots.get(i), icon, c -> pickWeapon(id));
        }
        int base = (rows - 1) * 9;
        back(p, base, View.MAIN, "the main menu");
        p.set(base + 4, Icon.of("minecraft:nether_star", "Weapon Menu item").color("aqua")
                .lore("A star that opens this menu").lore("on right click.").lore("Click to get one", "yellow"),
                c -> host.message(host.giveMenuItem()));
        closeButton(p, base + 8);
        return p;
    }

    /** The list page a weapon / tool was picked from. */
    private static View listOf(String id) {
        return Category.of(id) == Category.TOOL ? View.TOOLS : View.WEAPONS;
    }

    private static String listName(String id) {
        return "the " + Category.of(id).noun() + " list";
    }

    private void pickWeapon(String id) {
        if (!id.equals(weapon)) {
            weapon = id;
            variant = null;
            size = null;
            witherRadius = null;
            witherShots = null;
            resRadius = null;
            resPulses = null;
            adPreset = null;
            victims.clear();
            spot = Spot.HERE;
        }
        go(WeaponVariants.ids(id).isEmpty() ? View.ORDER : View.VARIANTS);
    }

    private Page variants() {
        List<String> ids = WeaponVariants.ids(weapon);
        int rows = gridRows(ids.size());
        Page p = new Page("variants", MenuWeapons.name(weapon, host.weaponName(weapon)) + ": pick a variant", rows);
        List<Integer> slots = grid(rows);
        String current = currentVariantSetting();
        for (int i = 0; i < ids.size() && i < slots.size(); i++) {
            String v = ids.get(i);
            Icon icon = Icon.of(MenuWeapons.variantItem(weapon, v), WeaponVariants.label(v)).color("gold")
                    .wrap(MenuWeapons.variantDescription(weapon, v), "gray");
            if (v.equals(current)) icon.lore("(server setting)", "dark_gray");
            if (v.equals(variant)) icon.glint(true).color("green");
            icon.lore("Click to choose", "yellow");
            p.set(slots.get(i), icon, c -> {
                variant = v;
                go(View.ORDER);
            });
        }
        int base = (rows - 1) * 9;
        back(p, base, listOf(weapon), listName(weapon));
        closeButton(p, base + 8);
        return p;
    }

    private String currentVariantSetting() {
        WeaponVariants.Spec spec = WeaponVariants.of(weapon);
        if (spec == null) return null;
        Settings s = host.system(systemOf(weapon));
        if (s == null || s.schema().get(spec.key()) == null) return null;
        return s.getString(spec.key());
    }

    /** Settings system of a weapon (for the server's current nuke size / variant). */
    static String systemOf(String weapon) {
        return switch (weapon) {
            case "nuke", "stab" -> ArsenalSchemas.OSC;
            case "wither" -> ArsenalSchemas.WITHER_CANNON;
            default -> weapon;
        };
    }

    private int systemNukeSize() {
        Settings s = host.system(ArsenalSchemas.OSC);
        return s == null ? NukePattern.DEFAULT_SIZE : s.getInt("nuke.size");
    }

    private String title() {
        String n = MenuWeapons.name(weapon, host.weaponName(weapon));
        return variant == null || variant.equals("default") ? n : n + " (" + WeaponVariants.label(variant) + ")";
    }

    private static String noun(String weapon, int n) {
        String one = switch (weapon) {
            case "railgun" -> "crossbow";
            case "stasistotem", "nulltotem" -> "totem";
            default -> "rod";
        };
        return n + " " + one + (n == 1 ? "" : "s");
    }

    private Page order() {
        Page p = new Page("order", title(), 5);
        // summary
        Icon sum = Icon.of(MenuWeapons.variantItem(weapon, variant == null ? "default" : variant), title()).color("gold").glint(true);
        sum.lore("Amount: " + noun(weapon, amount), "white");
        sum.lore("Infinite: " + (infinite ? "yes (never breaks)" : "no (breaks after its shot)"), "white");
        if (weapon.equals("nuke")) sum.lore("Explosion size: " + (size == null ? systemNukeSize() : size) + " rings", "white");
        if (weapon.equals("wither")) {
            sum.lore("Landing radius: " + (witherRadius == null ? fmt(systemWither("radius")) : witherRadius) + " blocks", "white");
            sum.lore("Salvos: " + (witherShots == null ? fmt(systemWither("shots")) : witherShots), "white");
        }
        if (weapon.equals(ResonatorSettings.WEAPON)) {
            sum.lore("Radius: " + (resRadius == null ? resSetting(ResonatorSettings.RADIUS) : resRadius) + " blocks", "white");
            sum.lore("Pulses: " + (resPulses == null ? resSetting(ResonatorSettings.PULSES) : resPulses), "white");
        }
        if (MenuWeapons.needsVictims(weapon)) {
            sum.wrap("Victims: " + (victims.isEmpty() ? "nobody yet" : String.join(", ", victims.values())), "white");
        }
        if (MenuWeapons.hasSpot(weapon)) sum.lore("Teleport to: " + spotName(spot), "white");
        if (weapon.equals(AirDefenseSettings.WEAPON)) {
            SettingsSchema.Preset pre = adPreset == null ? null : AirDefenseSettings.schema().preset(adPreset);
            sum.lore("Damage: " + (pre == null ? "server settings" : "preset " + pre.label()), "white");
        }
        p.show(4, sum);
        // amount
        for (int i = 0; i < AMOUNTS.length; i++) {
            int a = AMOUNTS[i];
            Icon ic = Icon.of(MenuWeapons.item(weapon), noun(weapon, a)).count(a);
            if (a == amount) ic.color("green").glint(true).lore("Selected", "green");
            else ic.color("white").lore("Click to pick", "yellow");
            p.set(10 + i, ic, c -> amount = a);
        }
        p.set(15, Icon.of(infinite ? "minecraft:lime_dye" : "minecraft:gray_dye", "Infinite: " + (infinite ? "On" : "Off"))
                .color(infinite ? "green" : "gray").lore("On: the item never breaks and").lore("fires again and again.")
                .lore("Click to turn " + (infinite ? "off" : "on"), "yellow"), c -> infinite = !infinite);
        // weapon specific row
        if (weapon.equals("nuke")) {
            int sys = systemNukeSize();
            int cur = size == null ? sys : size;
            p.set(20, Icon.of("minecraft:red_concrete", "Smaller").color("red").lore("-1 ring").lore("Shift-click: -5 rings"),
                    c -> size = clampSize(cur - (c.shift() ? 5 : 1)));
            Icon s = Icon.of("minecraft:tnt", "Explosion size: " + cur).color("gold").count(cur)
                    .lore(cur + " rings of TNT, from " + NukePattern.MIN_SIZE + " to " + NukePattern.MAX_SIZE)
                    .lore("Server setting: " + sys, "dark_gray");
            if (size != null) s.lore("Click: back to the server setting", "yellow");
            p.set(22, s, c -> size = null);
            p.set(24, Icon.of("minecraft:lime_concrete", "Bigger").color("green").lore("+1 ring").lore("Shift-click: +5 rings"),
                    c -> size = clampSize(cur + (c.shift() ? 5 : 1)));
        } else if (weapon.equals("wither")) {
            // per rod, like Wither Cannon 1.0.8's /withercannon give [player] [amount] [radius] [shots]
            int sysR = (int) Math.round(systemWither("radius"));
            int curR = witherRadius == null ? sysR : witherRadius;
            p.set(19, Icon.of("minecraft:red_concrete", "Smaller radius").color("red").lore("-1 block").lore("Shift-click: -10 blocks"),
                    c -> witherRadius = clampInt(curR - (c.shift() ? 10 : 1), 4, 200));
            Icon r = Icon.of("minecraft:wither_skeleton_skull", "Landing radius: " + curR).color("gold")
                    .lore(curR + " blocks, from 4 to 200").lore("Server setting: " + fmt(systemWither("radius")), "dark_gray");
            if (witherRadius != null) r.lore("Click: back to the server setting", "yellow");
            p.set(20, r, c -> witherRadius = null);
            p.set(21, Icon.of("minecraft:lime_concrete", "Bigger radius").color("green").lore("+1 block").lore("Shift-click: +10 blocks"),
                    c -> witherRadius = clampInt(curR + (c.shift() ? 10 : 1), 4, 200));
            int sysS = (int) Math.round(systemWither("shots"));
            int curS = witherShots == null ? sysS : witherShots;
            p.set(23, Icon.of("minecraft:red_concrete", "Fewer salvos").color("red").lore("-1 salvo").lore("Shift-click: -5 salvos"),
                    c -> witherShots = clampInt(curS - (c.shift() ? 5 : 1), 1, 100));
            Icon s = Icon.of("minecraft:fire_charge", "Salvos: " + curS).color("gold").count(Math.min(64, curS))
                    .lore("Times the cannon fires, 1 to 100").lore("Server setting: " + sysS, "dark_gray");
            if (witherShots != null) s.lore("Click: back to the server setting", "yellow");
            p.set(24, s, c -> witherShots = null);
            p.set(25, Icon.of("minecraft:lime_concrete", "More salvos").color("green").lore("+1 salvo").lore("Shift-click: +5 salvos"),
                    c -> witherShots = clampInt(curS + (c.shift() ? 5 : 1), 1, 100));
        } else if (weapon.equals(ResonatorSettings.WEAPON)) {
            // per rod, baked in as radius=N / pulses=N; limits and server values from the live resonator settings
            int sysR = resSetting(ResonatorSettings.RADIUS);
            int curR = resRadius == null ? sysR : resRadius;
            int minR = resLimit(ResonatorSettings.RADIUS, false), maxR = resLimit(ResonatorSettings.RADIUS, true);
            p.set(19, Icon.of("minecraft:red_concrete", "Smaller radius").color("red").lore("-1 block").lore("Shift-click: -10 blocks"),
                    c -> resRadius = clampInt(curR - (c.shift() ? 10 : 1), minR, maxR));
            Icon r = Icon.of("minecraft:echo_shard", "Radius: " + curR).color("gold").count(Math.min(64, curR))
                    .lore(curR + " blocks, from " + minR + " to " + maxR)
                    .lore("Hits everyone under the ring,", "gray").lore("including you;", "gray")
                    .lore("above the ring you are safe.", "gray")
                    .lore("Server setting: " + sysR, "dark_gray");
            if (resRadius != null) r.lore("Click: back to the server setting", "yellow");
            p.set(20, r, c -> resRadius = null);
            p.set(21, Icon.of("minecraft:lime_concrete", "Bigger radius").color("green").lore("+1 block").lore("Shift-click: +10 blocks"),
                    c -> resRadius = clampInt(curR + (c.shift() ? 10 : 1), minR, maxR));
            int sysP = resSetting(ResonatorSettings.PULSES);
            int curP = resPulses == null ? sysP : resPulses;
            int minP = resLimit(ResonatorSettings.PULSES, false), maxP = resLimit(ResonatorSettings.PULSES, true);
            p.set(23, Icon.of("minecraft:red_concrete", "Fewer pulses").color("red").lore("-1 pulse").lore("Shift-click: -5 pulses"),
                    c -> resPulses = clampInt(curP - (c.shift() ? 5 : 1), minP, maxP));
            Icon s = Icon.of("minecraft:sculk_shrieker", "Pulses: " + curP).color("gold").count(Math.min(64, curP))
                    .lore("Sonic domes per strike, " + minP + " to " + maxP)
                    .lore("Each pulse pops one totem;", "gray").lore("4 pulses wipe 3-totem targets.", "gray")
                    .lore("Server setting: " + sysP, "dark_gray");
            if (resPulses != null) s.lore("Click: back to the server setting", "yellow");
            p.set(24, s, c -> resPulses = null);
            p.set(25, Icon.of("minecraft:lime_concrete", "More pulses").color("green").lore("+1 pulse").lore("Shift-click: +5 pulses"),
                    c -> resPulses = clampInt(curP + (c.shift() ? 5 : 1), minP, maxP));
        } else if (weapon.equals(AirDefenseSettings.WEAPON)) {
            // per rod: one of the damage presets baked in (preset=<name>), or the live server settings
            Icon srv = Icon.of("minecraft:comparator", "Server settings").color(adPreset == null ? "green" : "white")
                    .glint(adPreset == null).wrap("The rod uses the Air Defense settings of the server when it fires.", "gray")
                    .lore(adPreset == null ? "Selected" : "Click to pick", adPreset == null ? "green" : "yellow");
            p.set(19, srv, c -> adPreset = null);
            int slot = 21;
            for (SettingsSchema.Preset pre : AirDefenseSettings.schema().presets()) {
                boolean sel = pre.name().equals(adPreset);
                Icon ic = Icon.of(pre.item(), "Preset: " + pre.label()).color(sel ? "green" : "gold").glint(sel)
                        .wrap(MenuText.capital(pre.summary()) + ".", "gray")
                        .lore(sel ? "Selected" : "Click to pick", sel ? "green" : "yellow");
                p.set(slot, ic, c -> adPreset = pre.name());
                slot += 2;
            }
        } else if (MenuWeapons.needsVictims(weapon)) {
            Icon v = Icon.of("minecraft:player_head", "Choose victims").color("gold");
            if (!victims.isEmpty()) v.head(victims.keySet().iterator().next());
            v.wrap(victims.isEmpty() ? "Nobody picked yet." : "Picked: " + String.join(", ", victims.values()), "gray");
            v.lore("Click to pick players", "yellow");
            p.set(22, v, c -> go(View.VICTIMS));
        } else if (MenuWeapons.hasSpot(weapon)) {
            spotButton(p, 20, Spot.HERE, "minecraft:grass_block", "Here", "Where you stand now.");
            if (weapon.equals("stasis")) {
                spotButton(p, 22, Spot.NONE, "minecraft:fishing_rod", "Where the bobber lands", "Decided when you cast.");
            } else if (spot == Spot.NONE) {
                spot = Spot.HERE;
            }
            spotButton(p, 24, Spot.LOOK, "minecraft:spyglass", "Where I look", "The block you look at now.");
        }
        // give
        boolean ready = !MenuWeapons.needsVictims(weapon) || !victims.isEmpty();
        Icon give = Icon.of(ready ? "minecraft:lime_concrete" : "minecraft:gray_concrete", "Give").color(ready ? "green" : "gray")
                .lore("Puts " + noun(weapon, amount) + " in your inventory.");
        if (!ready) give.lore("Pick at least one victim first!", "red");
        else give.wrap(MenuWeapons.howTo(weapon), "dark_gray").lore("Click to get it", "yellow");
        p.set(40, give, c -> give());
        back(p, 36, WeaponVariants.ids(weapon).isEmpty() ? listOf(weapon) : View.VARIANTS,
                WeaponVariants.ids(weapon).isEmpty() ? listName(weapon) : "the variants");
        closeButton(p, 44);
        return p;
    }

    private static int clampInt(int n, int min, int max) {
        return Math.max(min, Math.min(max, n));
    }

    private double systemWither(String key) {
        Settings s = host.system(ArsenalSchemas.WITHER_CANNON);
        return s == null ? (key.equals("radius") ? 57 : 10) : s.getDouble(key);
    }

    /** Live server value of a resonator key (the default when the system is missing). */
    private int resSetting(String key) {
        Settings s = host.system(ResonatorSettings.SYSTEM);
        if (s != null && s.schema().get(key) != null) return (int) Math.round(s.getDouble(key));
        SettingKey k = ResonatorSettings.schema().get(key);
        return (int) Math.round(((Number) k.defaultValue()).doubleValue());
    }

    /** Limit of a resonator key from its schema (radius 2-96, pulses 1-10). */
    private int resLimit(String key, boolean max) {
        Settings s = host.system(ResonatorSettings.SYSTEM);
        SettingKey k = s != null && s.schema().get(key) != null ? s.schema().get(key) : ResonatorSettings.schema().get(key);
        return (int) Math.round(max ? k.max() : k.min());
    }

    private static String fmt(double d) {
        return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
    }

    private static int clampSize(int n) {
        return Math.max(NukePattern.MIN_SIZE, Math.min(NukePattern.MAX_SIZE, n));
    }

    private String spotName(Spot s) {
        return switch (s) {
            case HERE -> "where you stood";
            case LOOK -> "the block you looked at";
            case NONE -> "where the bobber lands";
        };
    }

    private void spotButton(Page p, int slot, Spot s, String item, String name, String lore) {
        Icon i = Icon.of(item, name).lore(lore);
        if (spot == s) i.color("green").glint(true).lore("Selected", "green");
        else i.color("white").lore("Click to pick", "yellow");
        p.set(slot, i, c -> spot = s);
    }

    /** The order as it would be given now (tests). */
    public GiveOrder currentOrder() {
        List<PlayerRef> vs = new ArrayList<>();
        victims.forEach((u, n) -> vs.add(new PlayerRef(u, n)));
        String ov = weapon != null && weapon.equals("nuke") && size != null ? "nuke.size=" + size : null;
        if (weapon != null && weapon.equals("wither")) {
            List<String> parts = new ArrayList<>();
            if (witherRadius != null) parts.add("radius=" + witherRadius);
            if (witherShots != null) parts.add("shots=" + witherShots);
            ov = parts.isEmpty() ? null : String.join(" ", parts);
        }
        if (weapon != null && weapon.equals(ResonatorSettings.WEAPON)) {
            List<String> parts = new ArrayList<>();
            if (resRadius != null) parts.add(ResonatorSettings.RADIUS + "=" + resRadius);
            if (resPulses != null) parts.add(ResonatorSettings.PULSES + "=" + resPulses);
            ov = parts.isEmpty() ? null : String.join(" ", parts);
        }
        if (weapon != null && weapon.equals(AirDefenseSettings.WEAPON) && adPreset != null) ov = "preset=" + adPreset;
        return new GiveOrder(weapon, variant, amount, infinite, ov, vs, MenuWeapons.hasSpot(weapon == null ? "" : weapon) ? spot : null);
    }

    private void give() {
        if (MenuWeapons.needsVictims(weapon) && victims.isEmpty()) {
            host.message(Result.fail("Pick at least one victim first!"));
            go(View.VICTIMS);
            return;
        }
        Result r = host.give(currentOrder());
        host.message(r);
        if (r.ok()) close();
    }

    private Page victims() {
        List<PlayerRef> online = host.onlinePlayers();
        Page p = new Page("victims", "Pick victims", 6);
        int from = pageNo * PER_PAGE;
        for (int i = from; i < online.size() && i < from + PER_PAGE; i++) {
            PlayerRef pr = online.get(i);
            boolean picked = victims.containsKey(pr.uuid());
            Icon ic = Icon.of("minecraft:player_head", pr.name()).head(pr.uuid());
            if (picked) ic.color("green").glint(true).lore("Picked", "green").lore("Click to remove", "yellow");
            else ic.color("white").lore("Click to pick", "yellow");
            p.set(i - from, ic, c -> {
                if (victims.remove(pr.uuid()) == null) victims.put(pr.uuid(), pr.name());
            });
        }
        if (online.isEmpty()) p.show(22, Icon.of("minecraft:light_gray_dye", "Nobody online").color("gray"));
        back(p, 45, View.ORDER, "the amount page");
        pager(p, online.size());
        p.set(49, Icon.of("minecraft:lime_concrete", "Done").color("green").lore(victims.size() + " picked")
                .lore("Click to go back", "yellow"), c -> go(View.ORDER));
        closeButton(p, 53);
        return p;
    }

    // ------------------------------------------------------------------ settings

    /** Weapon settings / Tool settings: the settings systems of that category. */
    private Page systems(Category cat) {
        List<String> ids = new ArrayList<>(ArsenalSchemas.SYSTEMS.keySet());
        ids.removeIf(id -> host.system(id) == null || Category.ofSystem(id) != cat);
        int rows = gridRows(ids.size());
        Page p = new Page(cat == Category.TOOL ? "toolsystems" : "systems",
                (cat == Category.TOOL ? "Tool" : "Weapon") + " settings", rows);
        List<Integer> slots = grid(rows);
        for (int i = 0; i < ids.size() && i < slots.size(); i++) {
            String id = ids.get(i);
            SettingsSchema schema = ArsenalSchemas.SYSTEMS.get(id);
            int changed = 0;
            Settings live = host.system(id);
            for (SettingKey k : schema.keys()) {
                if (!String.valueOf(k.defaultValue()).equals(String.valueOf(live.get(k.path())))) changed++;
            }
            Icon ic = Icon.of(SettingLabels.systemItem(id), SettingLabels.systemName(id)).color("gold")
                    .lore(schema.keys().size() + " settings" + (changed == 0 ? "" : ", " + changed + " changed"))
                    .lore("Click to open", "yellow");
            p.set(slots.get(i), ic, c -> {
                system = id;
                systemsView = cat == Category.TOOL ? View.TOOL_SYSTEMS : View.SYSTEMS;
                go(View.KEYS);
            });
        }
        int base = (rows - 1) * 9;
        back(p, base, View.MAIN, "the main menu");
        closeButton(p, base + 8);
        return p;
    }

    /** One editable setting on a page. */
    public record Entry(String scope, Settings settings, SettingKey key) {
    }

    /** Every key of the open weapon system, in declaration order. */
    public List<Entry> systemEntries() {
        Settings s = host.system(system);
        List<Entry> out = new ArrayList<>();
        if (s == null) return out;
        for (SettingKey k : s.schema().keys()) out.add(new Entry(system, s, k));
        return out;
    }

    /** Every global key (most used first) plus the osc multi-dimensional switch. */
    public List<Entry> serverEntries() {
        Settings g = host.global();
        List<Entry> out = new ArrayList<>();
        Set<String> done = new LinkedHashSet<>();
        for (String id : SERVER_FIRST) {
            if (id.startsWith("osc:")) {
                Settings osc = host.system(ArsenalSchemas.OSC);
                SettingKey k = osc == null ? null : osc.schema().get(id.substring(4));
                if (k != null) out.add(new Entry(ArsenalSchemas.OSC, osc, k));
                continue;
            }
            SettingKey k = g.schema().get(id);
            if (k != null) {
                out.add(new Entry("global", g, k));
                done.add(id);
            }
        }
        for (SettingKey k : g.schema().keys()) if (!done.contains(k.path())) out.add(new Entry("global", g, k));
        return out;
    }

    private Page keys(String id, String title, List<Entry> entries, View parent) {
        Page p = new Page(id, title, 6);
        int pages = Math.max(1, (entries.size() + PER_PAGE - 1) / PER_PAGE);
        if (pageNo >= pages) pageNo = pages - 1;
        int from = pageNo * PER_PAGE;
        List<Entry> shown = new ArrayList<>();
        for (int i = from; i < entries.size() && i < from + PER_PAGE; i++) {
            Entry e = entries.get(i);
            shown.add(e);
            p.set(i - from, SettingEdit.icon(e.scope(), e.key(), e.settings().get(e.key().path())), c -> edit(e, c));
        }
        back(p, 45, parent, parent == View.MAIN ? "the main menu" : parent == View.TOOL_SYSTEMS ? "the tool settings" : "the weapon settings");
        if (view == View.SERVER) {
            p.set(47, Icon.of("minecraft:totem_of_undying", "Immortal players").color("gold")
                    .lore("Never drop below half a heart.").lore(host.immortals().size() + " player(s) now")
                    .lore("Click to pick players", "yellow"), c -> go(View.IMMORTAL));
        }
        if (view == View.KEYS) presetButtons(p);
        pager(p, entries.size());
        p.set(49, Icon.of("minecraft:water_bucket", "Reset to default").color("red")
                .lore("Puts every value on this page").lore("back to its default.").lore("Click to reset", "yellow"),
                c -> reset(shown));
        closeButton(p, 53);
        return p;
    }

    /** Bottom row slots of the preset buttons of a system page (beside back / pager / reset / close). */
    static final int[] PRESET_SLOTS = {46, 47, 51, 52};

    /** Preset buttons of the open system (Air Defense: Light / Normal / Heavy): one click sets the whole group. */
    private void presetButtons(Page p) {
        Settings s = host.system(system);
        if (s == null) return;
        int i = 0;
        for (SettingsSchema.Preset pre : s.schema().presets()) {
            if (i == PRESET_SLOTS.length) break;
            boolean active = s.schema().matches(pre, s);
            Icon ic = Icon.of(pre.item(), "Preset: " + pre.label()).color(active ? "green" : "gold").glint(active)
                    .wrap(MenuText.capital(pre.summary()) + ".", "gray");
            List<String> keys = new ArrayList<>();
            for (String k : pre.values().keySet()) keys.add(SettingLabels.of(system, s.schema().get(k)).name());
            ic.wrap("Sets: " + String.join(", ", keys) + ".", "dark_gray");
            ic.lore(active ? "Active now" : "Click to use it", active ? "green" : "yellow");
            p.set(PRESET_SLOTS[i++], ic, c -> {
                String err = s.applyPreset(pre.name());
                if (err != null) {
                    host.message(Result.fail(err));
                    return;
                }
                host.saved(system, "preset " + pre.name());
                host.message(Result.ok(SettingLabels.systemName(system) + ": preset " + pre.label() + " set"));
            });
        }
    }

    private void edit(Entry e, Click c) {
        SettingKey k = e.key();
        String r = SettingEdit.apply(e.settings(), k, SettingLabels.of(e.scope(), k), c);
        if (r == null) {
            String cmd = (e.scope().equals("global") ? "/oconfig " : "/orbital settings systems " + e.scope() + " ")
                    + k.path().replace('.', ' ') + " ";
            host.suggest("Click here, type the new " + SettingLabels.of(e.scope(), k).name() + " and press Enter", cmd);
            close();
        } else if (r.isEmpty()) {
            host.saved(e.scope(), k.path());
        } else {
            host.message(Result.fail(r));
        }
    }

    private void reset(List<Entry> shown) {
        Set<String> scopes = new LinkedHashSet<>();
        for (Entry e : shown) {
            e.settings().reset(e.key().path());
            scopes.add(e.scope());
        }
        for (String s : scopes) host.saved(s, "reset");
        host.message(Result.ok("Reset " + shown.size() + " setting(s) to default"));
    }

    private Page immortal() {
        Page p = new Page("immortal", "Immortal players", 6);
        Map<String, String> imm = host.immortals();
        List<PlayerRef> all = new ArrayList<>(host.onlinePlayers());
        Set<String> online = new LinkedHashSet<>();
        for (PlayerRef r : all) online.add(r.uuid());
        imm.forEach((u, n) -> {
            if (!online.contains(u)) all.add(new PlayerRef(u, n));
        });
        int from = pageNo * PER_PAGE;
        for (int i = from; i < all.size() && i < from + PER_PAGE; i++) {
            PlayerRef pr = all.get(i);
            boolean on = imm.containsKey(pr.uuid());
            Icon ic = online.contains(pr.uuid()) ? Icon.of("minecraft:player_head", pr.name()).head(pr.uuid())
                    : Icon.of("minecraft:name_tag", pr.name()).lore("(offline)", "dark_gray");
            if (on) ic.color("green").glint(true).lore("Immortal", "green").lore("Click to make mortal", "yellow");
            else ic.color("white").lore("Click to make immortal", "yellow");
            p.set(i - from, ic, c -> host.message(host.setImmortal(pr, !on)));
        }
        back(p, 45, View.SERVER, "server options");
        pager(p, all.size());
        closeButton(p, 53);
        return p;
    }

    // ------------------------------------------------------------------ rods, magazine, help

    private Page rods() {
        List<ArmedRod> rods = host.rods();
        Page p = new Page("rods", "My rods", 6);
        int from = pageNo * PER_PAGE;
        for (int i = from; i < rods.size() && i < from + PER_PAGE; i++) {
            ArmedRod r = rods.get(i);
            long x = r.hasAim() ? r.aimBlock()[0] : r.blockX();
            long y = r.hasAim() ? r.aimBlock()[1] : (long) Math.floor(r.y());
            long z = r.hasAim() ? r.aimBlock()[2] : r.blockZ();
            String dim = r.hasAim() && r.aimDim() != null ? r.aimDim() : r.dim();
            Icon ic = Icon.of(MenuWeapons.item(r.weapon()), MenuWeapons.name(r.weapon(), host.weaponName(r.weapon()))).color("gold")
                    .lore("Target: " + x + " " + y + " " + z, "white").lore("World: " + MenuText.dimension(dim))
                    .lore(r.landed() || r.hasAim() ? "Armed, waiting" : "Bobber still flying")
                    .lore("Left click: fire now", "yellow").lore("Right click: disarm", "yellow");
            p.set(i - from, ic, c -> host.message(c.right() ? host.disarmRod(r.id()) : host.fireRod(r.id())));
        }
        if (rods.isEmpty()) {
            p.show(22, Icon.of("minecraft:light_gray_dye", "No armed rods").color("gray")
                    .lore("Look at a block and cast an").lore("Unstable rod: it is armed there."));
        } else {
            p.set(49, Icon.of("minecraft:lava_bucket", "Disarm all").color("red").lore(rods.size() + " armed rod(s)")
                    .lore("Click to disarm every one", "yellow"), c -> host.message(host.clearRods()));
        }
        back(p, 45, View.MAIN, "the main menu");
        if (rods.size() > PER_PAGE) pager(p, rods.size());
        closeButton(p, 53);
        return p;
    }

    private Page magazine() {
        List<MagazineEntry> m = host.magazine();
        Page p = new Page("magazine", "Magazine", 6);
        int from = pageNo * PER_PAGE;
        for (int i = from; i < m.size() && i < from + PER_PAGE; i++) {
            MagazineEntry e = m.get(i);
            p.show(i - from, Icon.of(MenuWeapons.item(e.weapon()), "#" + (i + 1) + " " + MenuWeapons.name(e.weapon(),
                    host.weaponName(e.weapon()))).color("gold").count(1)
                    .lore("At " + e.x() + " " + e.y() + " " + e.z(), "white").lore("World: " + MenuText.dimension(e.dimension())));
        }
        if (m.isEmpty()) {
            p.set(22, Icon.of("minecraft:light_gray_dye", "Magazine is empty").color("gray")
                    .lore("Queue strikes with").lore("/orbital strike magazine add").lore("Click for the command", "yellow"),
                    c -> {
                        host.suggest("Click here, then add the target and the weapon",
                                "/orbital strike magazine add ~ ~ ~ nuke");
                        close();
                    });
        } else {
            Settings mag = host.system("magazine");
            String every = mag == null ? "" : " every " + SettingEdit.show(mag.schema().get("interval"),
                    SettingLabels.of("magazine", mag.schema().get("interval")), mag.get("interval"));
            p.set(47, Icon.of("minecraft:tnt", "Fire all").color("red").lore("Fires all " + m.size() + " strikes at once.")
                    .lore("Click to fire", "yellow"), c -> host.message(host.fireMagazine(true)));
            p.set(49, Icon.of("minecraft:repeater", "Fire in sequence").color("gold").lore("One strike after the other,")
                    .lore(every.isEmpty() ? "in order." : every.trim() + ".").lore("Click to fire", "yellow"),
                    c -> host.message(host.fireMagazine(false)));
            p.set(51, Icon.of("minecraft:lava_bucket", "Clear").color("red").lore("Removes every queued strike.")
                    .lore("Click to clear", "yellow"), c -> host.message(host.clearMagazine()));
        }
        back(p, 45, View.MAIN, "the main menu");
        if (m.size() > PER_PAGE) pager(p, m.size());
        closeButton(p, 53);
        return p;
    }

    private Page help() {
        Page p = new Page("help", "Help", 3);
        Icon book = Icon.of("minecraft:written_book", "How rods work").color("gold");
        for (String l : HELP_LINES) book.lore(l, "white");
        book.lore("Click for the full help in chat", "yellow");
        p.set(13, book, c -> {
            host.showHelp();
            close();
        });
        p.set(11, Icon.of("minecraft:paper", "Commands").color("gold").lore("Everything in this menu also")
                .lore("works as a command: /orbital help").lore("Click to show it in chat", "yellow"), c -> {
                    host.showHelp();
                    close();
                });
        p.set(15, Icon.of("minecraft:nether_star", "This menu").color("gold").lore("Open it again with /orbital")
                .lore("or the Weapon Menu star."), null);
        back(p, 18, View.MAIN, "the main menu");
        closeButton(p, 26);
        return p;
    }
}
