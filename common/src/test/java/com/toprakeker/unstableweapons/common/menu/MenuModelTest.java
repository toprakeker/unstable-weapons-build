package com.toprakeker.unstableweapons.common.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.menu.MenuHost.GiveOrder;
import com.toprakeker.unstableweapons.common.menu.MenuHost.PlayerRef;
import com.toprakeker.unstableweapons.common.menu.MenuHost.Result;
import com.toprakeker.unstableweapons.common.menu.MenuSession.View;
import com.toprakeker.unstableweapons.common.resonator.ResonatorSettings;
import com.toprakeker.unstableweapons.common.rod.ArmedRod;
import com.toprakeker.unstableweapons.common.settings.SettingKey;
import com.toprakeker.unstableweapons.common.settings.SettingType;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.settings.SettingsSchema;
import com.toprakeker.unstableweapons.common.weapon.Category;
import com.toprakeker.unstableweapons.common.weapon.BuiltinWeapons;
import com.toprakeker.unstableweapons.common.weapon.MagazineEntry;
import com.toprakeker.unstableweapons.common.weapon.WeaponKeys;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MenuModelTest {

    /** In-memory platform: records what the menu asked for. */
    static final class FakeHost implements MenuHost {
        final boolean admin;
        final boolean user;
        final Settings global = ArsenalSchemas.GLOBAL.create();
        final Map<String, Settings> systems = new LinkedHashMap<>();
        final List<GiveOrder> given = new ArrayList<>();
        final List<String> saved = new ArrayList<>();
        final List<Result> messages = new ArrayList<>();
        final List<String> suggested = new ArrayList<>();
        final List<ArmedRod> rods = new ArrayList<>();
        final List<String> fired = new ArrayList<>();
        final Map<String, String> immortal = new LinkedHashMap<>();
        int closes;

        FakeHost(boolean admin, boolean user) {
            this.admin = admin;
            this.user = user;
            for (SettingsSchema s : ArsenalSchemas.SYSTEMS.values()) systems.put(s.id(), s.create());
        }

        @Override public boolean isAdmin() { return admin; }
        @Override public boolean canUse() { return admin || user; }
        @Override public String uuid() { return "00000000-0000-0000-0000-000000000001"; }
        @Override public String name() { return "Viewer"; }
        @Override public List<String> weaponIds() { return MenuWeapons.ORDER; }
        @Override public String weaponName(String id) { return id; }
        @Override public Settings system(String id) { return systems.get(id); }
        @Override public Settings global() { return global; }
        @Override public void saved(String scope, String path) { saved.add(scope + ":" + path); }
        @Override public List<PlayerRef> onlinePlayers() {
            return List.of(new PlayerRef(uuid(), "Viewer"), new PlayerRef("00000000-0000-0000-0000-000000000002", "Victim"));
        }
        @Override public Result give(GiveOrder o) { given.add(o); return Result.ok("Gave"); }
        @Override public Result giveMenuItem() { return Result.ok("star"); }
        @Override public List<ArmedRod> rods() { return rods; }
        @Override public Result fireRod(String id) { fired.add("fire " + id); return Result.ok("fired"); }
        @Override public Result disarmRod(String id) { fired.add("disarm " + id); return Result.ok("disarmed"); }
        @Override public Result clearRods() { fired.add("clear"); return Result.ok("cleared"); }
        @Override public List<MagazineEntry> magazine() { return List.of(); }
        @Override public Result fireMagazine(boolean all) { return Result.ok("fired"); }
        @Override public Result clearMagazine() { return Result.ok("cleared"); }
        @Override public Map<String, String> immortals() { return immortal; }
        @Override public Result setImmortal(PlayerRef p, boolean on) {
            if (on) immortal.put(p.uuid(), p.name()); else immortal.remove(p.uuid());
            return Result.ok("ok");
        }
        @Override public void message(Result r) { messages.add(r); }
        @Override public void suggest(String text, String command) { suggested.add(command); }
        @Override public void showHelp() { }
        @Override public void close() { closes++; }
    }

    private static void click(MenuSession s, String name, Click c) {
        Page p = s.page();
        int slot = p.find(name);
        assertTrue(slot >= 0, "no button '" + name + "' on page " + p.id() + ": " + names(p));
        s.click(slot, c);
    }

    private static void click(MenuSession s, String name) {
        click(s, name, Click.LEFT);
    }

    private static List<String> names(Page p) {
        List<String> out = new ArrayList<>();
        p.buttons().values().forEach(b -> out.add(b.icon().name()));
        return out;
    }

    // ------------------------------------------------------------------ permissions

    @Test
    void guestSeesOnlyMyRodsAndHelp() {
        Page p = new MenuSession(new FakeHost(false, false)).page();
        assertEquals(List.of("My rods", "Help", "Close"), names(p));
    }

    @Test
    void trustedSeesWeaponsAndSettingsButNoServerOptions() {
        List<String> n = names(new MenuSession(new FakeHost(false, true)).page());
        assertEquals(List.of("Get weapons", "Get tools", "My rods", "Magazine", "Weapon settings", "Tool settings", "Help", "Close"), n);
        assertFalse(n.contains("Server options"));
    }

    @Test
    void opSeesEverything() {
        List<String> n = names(new MenuSession(new FakeHost(true, false)).page());
        assertEquals(List.of("Get weapons", "Get tools", "My rods", "Magazine", "Weapon settings", "Tool settings",
                "Server options", "Help", "Close"), n);
    }

    @Test
    void pagesAViewerMayNotSeeFallBackToTheMainMenu() {
        MenuSession guest = new MenuSession(new FakeHost(false, false));
        for (View v : List.of(View.WEAPONS, View.TOOLS, View.SYSTEMS, View.TOOL_SYSTEMS, View.SERVER, View.MAGAZINE, View.IMMORTAL)) {
            guest.open(v);
            assertEquals("main", guest.page().id(), v.name());
        }
        MenuSession trusted = new MenuSession(new FakeHost(false, true));
        trusted.open(View.SERVER);
        assertEquals("main", trusted.page().id());
        trusted.open(View.SYSTEMS);
        assertEquals("systems", trusted.page().id());
    }

    // ------------------------------------------------------------------ get weapons

    @Test
    void nukeRingsFlowGivesTheVariantWithSizeAndAmount() {
        FakeHost h = new FakeHost(true, true);
        MenuSession s = new MenuSession(h);
        click(s, "Get weapons");
        assertEquals("weapons", s.page().id());
        click(s, "Nuke");
        assertEquals("variants", s.page().id());
        assertEquals(6, s.page().buttons().size() - 2, names(s.page()).toString()); // 6 variants + back + close
        click(s, "Rings");
        Page order = s.page();
        assertEquals("order", order.id());
        assertEquals("Nuke (Rings)", order.title());
        click(s, "5 rods");
        click(s, "Bigger", Click.SHIFT_LEFT); // 10 -> 15
        click(s, "Smaller");                   // 15 -> 14
        click(s, "Give");
        assertEquals(1, h.given.size());
        GiveOrder o = h.given.get(0);
        assertEquals("nuke", o.weapon());
        assertEquals("rings", o.variant());
        assertEquals(5, o.amount());
        assertEquals("nuke.size=14", o.overrides());
        assertFalse(o.infinite());
        assertTrue(s.closed());
        assertEquals(1, h.closes);
    }

    @Test
    void witherRadiusAndSalvosAreBakedIntoTheRodLikeWitherCannonGive() {
        FakeHost h = new FakeHost(true, true);
        h.systems.get("withercannon").set("radius", "57");
        h.systems.get("withercannon").set("shots", "10");
        MenuSession s = new MenuSession(h);
        s.open(View.WEAPONS);
        click(s, "Wither Cannon");
        click(s, "Default");
        assertEquals("order", s.page().id());
        assertTrue(names(s.page()).contains("Landing radius: 57"), names(s.page()).toString());
        assertTrue(names(s.page()).contains("Salvos: 10"), names(s.page()).toString());
        click(s, "Smaller radius", Click.SHIFT_LEFT); // 57 -> 47
        click(s, "Smaller radius");                  // 47 -> 46
        click(s, "Fewer salvos", Click.SHIFT_LEFT);  // 10 -> 5
        click(s, "More salvos");                     // 5 -> 6
        click(s, "Give");
        GiveOrder o = h.given.get(0);
        assertEquals("wither", o.weapon());
        assertEquals("radius=46 shots=6", o.overrides());
    }

    private static Icon icon(Page p, String prefix) {
        int slot = p.findPrefix(prefix);
        assertTrue(slot >= 0, "no button '" + prefix + "...' on page " + p.id() + ": " + names(p));
        return p.icon(slot);
    }

    private static String lore(Icon i) {
        StringBuilder b = new StringBuilder();
        for (Icon.Line l : i.lore()) b.append(l.text()).append('\n');
        return b.toString();
    }

    /** What GiveService does with the menu's overrides: key=value pairs, stored lower case on Paper. */
    private static Settings bakedRod(FakeHost h, GiveOrder o, boolean paperLowerCase) {
        Map<String, String> ov = new LinkedHashMap<>();
        if (o.overrides() != null) {
            for (String pair : o.overrides().split(" ")) {
                String[] kv = pair.split("=", 2);
                ov.put(paperLowerCase ? kv[0].toLowerCase(java.util.Locale.ROOT) : kv[0], kv[1]);
            }
        }
        return h.systems.get(ResonatorSettings.SYSTEM).withOverrides(ov);
    }

    @Test
    void resonatorRowShowsTheLiveServerValuesAndBakesRadiusAndPulses() {
        FakeHost h = new FakeHost(true, true);
        MenuSession s = new MenuSession(h);
        s.open(View.WEAPONS);
        click(s, "Sonic Resonator");
        Page p = s.page();
        assertEquals("order", p.id(), "no variants: straight to the amount page");
        // default server settings: radius 36, pulses 1
        assertEquals(19, p.find("Smaller radius"));
        assertEquals(20, p.findPrefix("Radius: "));
        assertEquals(21, p.find("Bigger radius"));
        assertEquals(23, p.find("Fewer pulses"));
        assertEquals(24, p.findPrefix("Pulses: "));
        assertEquals(25, p.find("More pulses"));
        Icon r = icon(p, "Radius: ");
        assertEquals("Radius: 36", r.name());
        assertEquals("minecraft:echo_shard", r.item());
        assertTrue(lore(r).contains("36 blocks, from 2 to 96"), lore(r));
        assertTrue(lore(r).contains("Server setting: 36"), lore(r));
        assertTrue(lore(r).contains("including you"), lore(r));
        assertTrue(lore(r).contains("above the ring you are safe"), lore(r));
        assertFalse(lore(r).contains("back to the server setting"), "untouched: nothing to reset");
        Icon pu = icon(p, "Pulses: ");
        assertEquals("Pulses: 1", pu.name());
        assertEquals("minecraft:sculk_shrieker", pu.item());
        assertTrue(lore(pu).contains("Each pulse pops one totem;"), lore(pu));
        assertTrue(lore(pu).contains("4 pulses wipe 3-totem targets."), lore(pu));
        assertTrue(lore(pu).contains("Server setting: 1"), lore(pu));
        // the summary shows them too
        assertTrue(lore(p.icon(4)).contains("Radius: 36 blocks"), lore(p.icon(4)));
        assertTrue(lore(p.icon(4)).contains("Pulses: 1"), lore(p.icon(4)));

        click(s, "Smaller radius", Click.SHIFT_LEFT); // 36 -> 26
        for (int i = 0; i < 6; i++) click(s, "Smaller radius"); // -> 20
        click(s, "More pulses");                      // 1 -> 2
        click(s, "More pulses", Click.SHIFT_LEFT);    // 2 -> 7
        click(s, "Fewer pulses", Click.SHIFT_LEFT);   // 7 -> 2
        click(s, "More pulses");                      // -> 3
        click(s, "More pulses");                      // -> 4
        p = s.page();
        assertEquals("Radius: 20", icon(p, "Radius: ").name());
        assertTrue(lore(icon(p, "Radius: ")).contains("Click: back to the server setting"));
        assertEquals("Pulses: 4", icon(p, "Pulses: ").name());
        click(s, "Give");
        GiveOrder o = h.given.get(0);
        assertEquals("resonator", o.weapon());
        assertEquals("radius=20 pulses=4", o.overrides());
        // the rod fires with them, on Fabric (keys as given) and Paper (NamespacedKeys are lower case)
        for (boolean paper : new boolean[] {false, true}) {
            ResonatorSettings.Params rp = ResonatorSettings.params(bakedRod(h, o, paper), false);
            assertEquals(20, rp.radius(), "radius on " + (paper ? "Paper" : "Fabric"));
            assertEquals(4, rp.pulses());
            assertEquals(40, rp.interval(), "the rest follows the server");
        }
        assertEquals(36, h.systems.get("resonator").getInt("radius"), "the server setting is untouched");
        assertEquals(1, h.systems.get("resonator").getInt("pulses"));
    }

    @Test
    void resonatorFollowsChangedServerSettingsClampsToTheSchemaAndResets() {
        FakeHost h = new FakeHost(true, true);
        assertNull(h.systems.get("resonator").set("radius", "50"));
        assertNull(h.systems.get("resonator").set("pulses", "3"));
        MenuSession s = new MenuSession(h);
        s.open(View.WEAPONS);
        click(s, "Sonic Resonator");
        assertEquals("Radius: 50", icon(s.page(), "Radius: ").name(), "live server value, not a hardcoded 36");
        assertEquals("Pulses: 3", icon(s.page(), "Pulses: ").name());
        assertTrue(lore(icon(s.page(), "Radius: ")).contains("Server setting: 50"));
        click(s, "Give");
        assertNull(h.given.get(0).overrides(), "untouched: the rod follows the server settings");

        s = new MenuSession(h);
        s.open(View.WEAPONS);
        click(s, "Sonic Resonator");
        for (int i = 0; i < 10; i++) click(s, "Bigger radius", Click.SHIFT_LEFT);
        for (int i = 0; i < 5; i++) click(s, "More pulses", Click.SHIFT_LEFT);
        assertEquals("radius=96 pulses=10", s.currentOrder().overrides(), "clamped to 96 / 10");
        for (int i = 0; i < 20; i++) click(s, "Smaller radius", Click.SHIFT_LEFT);
        for (int i = 0; i < 5; i++) click(s, "Fewer pulses", Click.SHIFT_LEFT);
        assertEquals("radius=2 pulses=1", s.currentOrder().overrides(), "clamped to 2 / 1");
        click(s, "Radius: 2");
        assertEquals("pulses=1", s.currentOrder().overrides(), "click on the radius = back to the server setting");
        click(s, "Pulses: 1");
        assertNull(s.currentOrder().overrides());
        // a new weapon pick forgets the picks
        click(s, "Bigger radius");
        click(s, "Back");
        click(s, "Wither Cannon");
        click(s, "Back");
        click(s, "Sonic Resonator");
        assertNull(s.currentOrder().overrides());
    }


    // ------------------------------------------------------------------ weapons and tools

    @Test
    void everyIdHasACategoryAndTheListsAreToprakS() {
        assertEquals(List.of("nuke", "stab", "wither", "wolf", "railgun", "boss", "resonator", "airdefense"), Category.WEAPONS);
        assertEquals(List.of("mafia", "thorns", "stasis", "stasistotem", "nulltotem", "magazine"), Category.TOOLS);
        // every registered weapon id: the built-ins, the weapons agent's ids, the resonator
        List<String> registered = new ArrayList<>(List.of(BuiltinWeapons.NUKE.id(), BuiltinWeapons.STAB.id(), BuiltinWeapons.WOLF.id(),
                BuiltinWeapons.STASIS.id(), BuiltinWeapons.RAILGUN.id(), BuiltinWeapons.WITHER.id(), WeaponKeys.BOSS, WeaponKeys.MAFIA,
                WeaponKeys.THORNS, WeaponKeys.NULL_TOTEM, WeaponKeys.STASIS_TOTEM, WeaponKeys.MAGAZINE,
                com.toprakeker.unstableweapons.common.resonator.ResonatorSettings.WEAPON,
                com.toprakeker.unstableweapons.common.airdefense.AirDefenseSettings.WEAPON));
        for (String id : registered) assertTrue(Category.known(id), id + " has no category");
        assertEquals(new HashSet<>(registered), new HashSet<>(MenuWeapons.ORDER), "menu order = the registered ids");
        for (String id : Category.WEAPONS) assertEquals(Category.WEAPON, Category.of(id), id);
        for (String id : Category.TOOLS) assertEquals(Category.TOOL, Category.of(id), id);
        assertEquals(Category.TOOL, BuiltinWeapons.STASIS.category());
        assertEquals(Category.WEAPON, BuiltinWeapons.WITHER.category());
        // every settings system belongs to one side
        for (String sys : ArsenalSchemas.SYSTEMS.keySet()) assertNotNull(Category.ofSystem(sys), sys);
        assertEquals(Category.TOOL, Category.ofSystem("nullTotem"));
        assertEquals(Category.WEAPON, Category.ofSystem("withercannon"));
    }

    @Test
    void getWeaponsAndGetToolsListOnlyTheirOwnIds() {
        FakeHost h = new FakeHost(true, true);
        MenuSession s = new MenuSession(h);
        click(s, "Get weapons");
        Page w = s.page();
        assertEquals("weapons", w.id());
        assertEquals("Get weapons", w.title());
        for (String id : Category.WEAPONS) assertTrue(w.find(MenuWeapons.name(id, null)) >= 0, id);
        for (String id : Category.TOOLS) assertTrue(w.find(MenuWeapons.name(id, null)) < 0, id);
        click(s, "Back");
        click(s, "Get tools");
        Page t = s.page();
        assertEquals("tools", t.id());
        assertEquals("Get tools", t.title());
        for (String id : Category.TOOLS) assertTrue(t.find(MenuWeapons.name(id, null)) >= 0, id);
        for (String id : Category.WEAPONS) assertTrue(t.find(MenuWeapons.name(id, null)) < 0, id);
        // a tool's amount page goes back to the tool list; give uses the same id as /orbital give
        click(s, "Mafia Rod");
        assertTrue(lore(s.page().icon(s.page().find("Back"))).contains("the tool list"));
        click(s, "Back");
        assertEquals("tools", s.page().id());
        click(s, "Magazine Rod");
        click(s, "Give");
        assertEquals("magazine", h.given.get(0).weapon());
    }

    @Test
    void weaponAndToolSettingsSplitTheSystems() {
        FakeHost h = new FakeHost(true, true);
        MenuSession s = new MenuSession(h);
        click(s, "Weapon settings");
        Page w = s.page();
        assertEquals("Weapon settings", w.title());
        click(s, "Back");
        click(s, "Tool settings");
        Page t = s.page();
        assertEquals("Tool settings", t.title());
        for (String sys : ArsenalSchemas.SYSTEMS.keySet()) {
            String n = SettingLabels.systemName(sys);
            boolean tool = Category.ofSystem(sys) == Category.TOOL;
            assertEquals(tool, t.find(n) >= 0, sys + " on Tool settings");
            assertEquals(!tool, w.find(n) >= 0, sys + " on Weapon settings");
        }
        click(s, SettingLabels.systemName("mafia"));
        assertEquals("keys", s.page().id());
        assertTrue(lore(s.page().icon(s.page().find("Back"))).contains("the tool settings"));
        click(s, "Back");
        assertEquals("Tool settings", s.page().title());
    }

    @Test
    void weaponsAndToolsHaveTheirOwnWordsInTheHelpPage() {
        assertTrue(String.join(" ", MenuSession.HELP_LINES).contains("'Get tools'"));
    }

    @Test
    void witherUntouchedRadiusAndSalvosFollowTheServerAndAreClamped() {
        FakeHost h = new FakeHost(true, true);
        MenuSession s = new MenuSession(h);
        s.open(View.WEAPONS);
        click(s, "Wither Cannon");
        click(s, "Default");
        click(s, "Give");
        assertNull(h.given.get(0).overrides(), "nothing changed: the rod follows the server settings");
        s = new MenuSession(h);
        s.open(View.WEAPONS);
        click(s, "Wither Cannon");
        click(s, "Default");
        for (int i = 0; i < 10; i++) click(s, "Smaller radius", Click.SHIFT_LEFT);
        for (int i = 0; i < 30; i++) click(s, "More salvos", Click.SHIFT_LEFT);
        click(s, "Give");
        assertEquals("radius=4 shots=100", h.given.get(1).overrides());
    }

    @Test
    void nukeSizeIsClampedAndUntouchedSizeIsNotBakedIn() {
        FakeHost h = new FakeHost(true, true);
        MenuSession s = new MenuSession(h);
        s.open(View.WEAPONS);
        click(s, "Nuke");
        click(s, "Default");
        for (int i = 0; i < 10; i++) click(s, "Bigger", Click.SHIFT_LEFT);
        assertEquals("nuke.size=32", s.currentOrder().overrides());
        for (int i = 0; i < 10; i++) click(s, "Smaller", Click.SHIFT_LEFT);
        assertEquals("nuke.size=1", s.currentOrder().overrides());
        click(s, "Explosion size: 1"); // back to the server setting
        assertNull(s.currentOrder().overrides());
        click(s, "Infinite: Off");
        assertTrue(s.currentOrder().infinite());
    }

    @Test
    void weaponsWithoutVariantsGoStraightToTheAmountPage() {
        MenuSession s = new MenuSession(new FakeHost(true, true));
        s.open(View.WEAPONS);
        click(s, "Railgun");
        assertEquals("order", s.page().id());
        assertTrue(s.page().find("1 crossbow") >= 0);
    }

    @Test
    void thornsNeedsAVictimBeforeGive() {
        FakeHost h = new FakeHost(true, true);
        MenuSession s = new MenuSession(h);
        s.open(View.TOOLS);
        click(s, "Thorns Machine");
        click(s, "Give");
        assertTrue(h.given.isEmpty());
        assertFalse(h.messages.get(0).ok());
        assertEquals("victims", s.page().id());
        click(s, "Victim");
        click(s, "Done");
        click(s, "Give");
        assertEquals(1, h.given.size());
        assertEquals("Victim", h.given.get(0).victims().get(0).name());
    }

    @Test
    void stasisOffersHereAndWhereILook() {
        MenuSession s = new MenuSession(new FakeHost(true, true));
        s.open(View.TOOLS);
        click(s, "Stasis Rod");
        assertEquals(MenuHost.Spot.HERE, s.currentOrder().spot());
        click(s, "Where I look");
        assertEquals(MenuHost.Spot.LOOK, s.currentOrder().spot());
        assertTrue(s.page().find("Here") >= 0);
    }

    // ------------------------------------------------------------------ settings

    /** Every button of a keys page, over all its pages. */
    private static List<Page.Button> allSettingButtons(MenuSession s) {
        List<Page.Button> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int guard = 0; guard < 20; guard++) {
            Page p = s.page();
            for (int slot = 0; slot < MenuSession.PER_PAGE; slot++) {
                Page.Button b = p.at(slot);
                if (b != null && seen.add(p.id() + guard + ":" + slot)) out.add(b);
            }
            int next = p.find("Next page");
            if (next < 0) break;
            s.click(next, Click.LEFT);
        }
        return out;
    }

    @Test
    void everySystemKeyHasAButtonWithAPlainName() {
        FakeHost h = new FakeHost(true, true);
        for (SettingsSchema schema : ArsenalSchemas.SYSTEMS.values()) {
            MenuSession s = new MenuSession(h);
            s.open(Category.ofSystem(schema.id()) == Category.TOOL ? View.TOOL_SYSTEMS : View.SYSTEMS);
            click(s, SettingLabels.systemName(schema.id()));
            assertEquals("keys", s.page().id(), schema.id());
            List<Page.Button> buttons = allSettingButtons(s);
            assertEquals(schema.keys().size(), buttons.size(), schema.id());
            for (Page.Button b : buttons) {
                String n = b.icon().name();
                assertFalse(n.isBlank());
                assertFalse(n.contains("."), schema.id() + ": " + n);
                assertTrue(b.icon().lore().stream().anyMatch(l -> l.text().startsWith("Now: ")), n);
                assertTrue(b.icon().lore().stream().anyMatch(l -> l.text().startsWith("Default: ")), n);
            }
        }
    }

    @Test
    void serverOptionsHaveEveryGlobalKeyPlusMultiDimensional() {
        MenuSession s = new MenuSession(new FakeHost(true, true));
        s.open(View.SERVER);
        List<Page.Button> buttons = allSettingButtons(s);
        assertEquals(ArsenalSchemas.GLOBAL.keys().size() + 1, buttons.size());
        assertEquals("Rod mode", buttons.get(0).icon().name());
        assertTrue(buttons.stream().anyMatch(b -> b.icon().name().equals("Works in every dimension")));
        s.open(View.SERVER);
        assertTrue(s.page().find("Immortal players") >= 0);
    }

    @Test
    void labelsAreReadableForEveryKey() {
        List<SettingsSchema> all = new ArrayList<>(ArsenalSchemas.SYSTEMS.values());
        all.add(ArsenalSchemas.GLOBAL);
        for (SettingsSchema schema : all) {
            for (SettingKey k : schema.keys()) {
                SettingLabels.Label l = SettingLabels.of(schema.id(), k);
                assertFalse(l.name().isBlank(), k.path());
                assertFalse(l.name().contains("."), k.path() + " -> " + l.name());
                if (k.type() == SettingType.INT || k.type() == SettingType.DOUBLE) {
                    assertTrue(SettingEdit.step(k, l) > 0, k.path());
                }
            }
        }
        assertEquals("Explosion size", SettingLabels.of("osc", ArsenalSchemas.SYSTEMS.get("osc").get("nuke.size")).name());
    }

    @Test
    void booleanToggleSavesThroughTheHost() {
        FakeHost h = new FakeHost(true, true);
        MenuSession s = new MenuSession(h);
        s.open(View.SYSTEMS);
        click(s, "Nuke & Stab");
        boolean before = h.system("osc").getBool("nuke.isolateStrikes");
        click(s, "Keep nuke shapes apart");
        assertEquals(!before, h.system("osc").getBool("nuke.isolateStrikes"));
        assertEquals(List.of("osc:nuke.isolateStrikes"), h.saved);
    }

    @Test
    void numbersStepAndClamp() {
        FakeHost h = new FakeHost(true, true);
        MenuSession s = new MenuSession(h);
        s.open(View.SYSTEMS);
        click(s, "Nuke & Stab");
        click(s, "Explosion size");                       // 10 -> 11
        assertEquals(11, h.system("osc").getInt("nuke.size"));
        click(s, "Explosion size", Click.SHIFT_RIGHT);    // 11 - 10 = 1
        assertEquals(1, h.system("osc").getInt("nuke.size"));
        click(s, "Explosion size", Click.RIGHT);          // clamp at 1
        assertEquals(1, h.system("osc").getInt("nuke.size"));
        for (int i = 0; i < 5; i++) click(s, "Explosion size", Click.SHIFT_LEFT);
        assertEquals(32, h.system("osc").getInt("nuke.size")); // clamp at max
        click(s, "Explosion power", Click.RIGHT);         // 4.0 - 0.5
        assertEquals(3.5, h.system("osc").getDouble("explosion.power"), 1e-9);
        click(s, "Reset to default");
        assertEquals(10, h.system("osc").getInt("nuke.size"));
        assertEquals(4.0, h.system("osc").getDouble("explosion.power"), 1e-9);
    }

    @Test
    void doublesDoNotCollectRoundingNoise() {
        SettingKey k = SettingKey.decimal("x", 0.1, 0, 1, "x");
        assertEquals("0.15", SettingEdit.bump(k, 0.1, Click.LEFT, 0.05));
        assertEquals("1", SettingEdit.bump(k, 0.95, Click.SHIFT_LEFT, 0.05));
        assertEquals("0", SettingEdit.bump(k, 0.3, Click.SHIFT_RIGHT, 0.05));
    }

    @Test
    void choicesCycleBothWays() {
        SettingKey k = SettingKey.choice("t", "a", () -> List.of("a", "b", "c"), "t");
        assertEquals("b", SettingEdit.cycle(k, "a", false));
        assertEquals("a", SettingEdit.cycle(k, "c", false));
        assertEquals("c", SettingEdit.cycle(k, "a", true));
        FakeHost h = new FakeHost(true, true);
        MenuSession s = new MenuSession(h);
        s.open(View.SERVER);
        String before = h.global.getString("rod");
        click(s, "Rod mode");
        assertFalse(before.equals(h.global.getString("rod")));
        assertTrue(h.saved.contains("global:rod"));
    }

    @Test
    void textKeysAreEditedInChat() {
        FakeHost h = new FakeHost(true, true);
        MenuSession s = new MenuSession(h);
        s.open(View.SERVER);
        click(s, "Ban message");
        assertEquals(List.of("/oconfig deathban message "), h.suggested);
        assertTrue(s.closed());
    }

    @Test
    void immortalPickerToggles() {
        FakeHost h = new FakeHost(true, true);
        MenuSession s = new MenuSession(h);
        s.open(View.SERVER);
        click(s, "Immortal players");
        click(s, "Victim");
        assertTrue(h.immortal.containsValue("Victim"));
        click(s, "Victim");
        assertFalse(h.immortal.containsValue("Victim"));
    }

    // ------------------------------------------------------------------ rods

    @Test
    void myRodsFireAndDisarm() {
        FakeHost h = new FakeHost(false, false);
        ArmedRod r = new ArmedRod("rod-1", h.uuid(), "Viewer", "nuke", "minecraft:overworld", 10.5, 57, -3.5);
        h.rods.add(r);
        MenuSession s = new MenuSession(h);
        click(s, "My rods");
        Page p = s.page();
        assertEquals("rods", p.id());
        assertTrue(p.at(0).icon().plain().contains("Target: 10 57 -4"), p.at(0).icon().plain());
        s.click(0, Click.LEFT);
        s.click(0, Click.RIGHT);
        click(s, "Disarm all");
        assertEquals(List.of("fire rod-1", "disarm rod-1", "clear"), h.fired);
    }

    @Test
    void otherClicksDoNothing() {
        FakeHost h = new FakeHost(true, true);
        MenuSession s = new MenuSession(h);
        Page p = s.page();
        s.click(p.find("Get weapons"), Click.OTHER);
        assertEquals("main", s.page().id());
        s.click(3, Click.LEFT); // filler
        assertEquals("main", s.page().id());
        assertNotNull(s.page().at(22));
    }

    // ------------------------------------------------------------------ Air Defense (0.3.1)

    @Test
    void airDefensePageHasEveryKeyAndThePresetButtons() {
        FakeHost h = new FakeHost(true, true);
        MenuSession s = new MenuSession(h);
        s.open(View.SYSTEMS);
        click(s, "Air Defense");
        Page p = s.page();
        assertEquals("keys", p.id());
        List<String> n = names(p);
        Settings ad = h.system("airdefense");
        for (com.toprakeker.unstableweapons.common.settings.SettingKey k : ad.schema().keys()) {
            assertTrue(n.contains(SettingLabels.of("airdefense", k).name()), k.path() + " has a button: " + n);
        }
        assertTrue(ad.schema().keys().size() <= MenuSession.PER_PAGE, "one page");
        assertEquals(46, p.find("Preset: Light"));
        assertEquals(47, p.find("Preset: Normal"));
        assertEquals(51, p.find("Preset: Heavy"));
        assertTrue(p.buttons().get(47).icon().glint(), "Normal is active with the defaults");
        click(s, "Preset: Heavy");
        assertTrue(ad.getBool("ignoreCooldown"));
        assertEquals(0.0, ad.getDouble("popInterval"));
        assertEquals(List.of("airdefense:preset heavy"), h.saved);
        assertTrue(s.page().buttons().get(51).icon().glint(), "Heavy active now");
        assertFalse(s.page().buttons().get(47).icon().glint());
        click(s, "Time between totem pops");                  // 0 -> 0.5 s
        assertEquals(0.5, ad.getDouble("popInterval"), 1e-9);
        assertFalse(s.page().buttons().get(51).icon().glint(), "a changed key: no preset active");
        click(s, "Damage", Click.RIGHT);                       // 1.0 -> 0.95
        assertEquals(0.95, ad.getDouble("damageScale"), 1e-9);
        click(s, "Spare the shooter");
        assertFalse(ad.getBool("protectShooter"));
        click(s, "Reset to default");
        assertTrue(ad.schema().matches(ad.schema().preset("normal"), ad));
        assertTrue(ad.getBool("protectShooter"));
    }

    @Test
    void airDefenseOrderPageBakesAPreset() {
        FakeHost h = new FakeHost(true, true);
        MenuSession s = new MenuSession(h);
        s.open(View.WEAPONS);
        click(s, "Air Defense");
        Page p = s.page();
        assertEquals("order", p.id());
        assertEquals(19, p.find("Server settings"));
        assertEquals(21, p.find("Preset: Light"));
        assertEquals(23, p.find("Preset: Normal"));
        assertEquals(25, p.find("Preset: Heavy"));
        assertNull(s.currentOrder().overrides(), "server settings by default");
        click(s, "Preset: Heavy");
        assertEquals("preset=heavy", s.currentOrder().overrides());
        click(s, "Server settings");
        assertNull(s.currentOrder().overrides());
        click(s, "Preset: Light");
        click(s, "Give");
        assertEquals("preset=light", h.given.get(0).overrides());
    }
}
