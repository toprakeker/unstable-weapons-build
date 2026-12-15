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
import com.toprakeker.unstableweapons.common.rod.ArmedRod;
import com.toprakeker.unstableweapons.common.settings.SettingKey;
import com.toprakeker.unstableweapons.common.settings.SettingType;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.settings.SettingsSchema;
import com.toprakeker.unstableweapons.common.weapon.MagazineEntry;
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
        assertTrue(n.containsAll(List.of("Get weapons", "My rods", "Magazine", "Weapon settings", "Help")), n.toString());
        assertFalse(n.contains("Server options"));
    }

    @Test
    void opSeesEverything() {
        List<String> n = names(new MenuSession(new FakeHost(true, false)).page());
        assertEquals(List.of("Get weapons", "My rods", "Magazine", "Weapon settings", "Server options", "Help", "Close"), n);
    }

    @Test
    void pagesAViewerMayNotSeeFallBackToTheMainMenu() {
        MenuSession guest = new MenuSession(new FakeHost(false, false));
        for (View v : List.of(View.WEAPONS, View.SYSTEMS, View.SERVER, View.MAGAZINE, View.IMMORTAL)) {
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
        s.open(View.WEAPONS);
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
        s.open(View.WEAPONS);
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
            s.open(View.SYSTEMS);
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
}
