package com.toprakeker.unstableweapons.common;

import static org.junit.jupiter.api.Assertions.*;

import com.toprakeker.unstableweapons.common.config.ArsenalConfig;
import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.settings.Settings;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class HelpTextTest {

    private static final List<String> WEAPONS = List.of("nuke", "stab", "wolf", "stasis", "railgun", "wither", "boss",
            "mafia", "thorns", "nulltotem", "stasistotem", "magazine");
    private static final HelpText.Viewer OP = new HelpText.Viewer("toprakeker", true, true);
    private static final HelpText.Viewer TRUSTED = new HelpText.Viewer("friend", false, true);
    private static final HelpText.Viewer GUEST = new HelpText.Viewer("guest", false, false);

    private static String text(List<HelpText.Line> lines) {
        return lines.stream().map(HelpText.Line::plain).collect(Collectors.joining("\n"));
    }

    private static List<String> suggestions(List<HelpText.Line> lines) {
        return lines.stream().flatMap(l -> l.segs().stream()).map(HelpText.Seg::suggest).filter(s -> s != null).toList();
    }

    @Test
    void pageOneHasAGiveExamplePerWeapon() {
        List<HelpText.Line> p = HelpText.page(1, WEAPONS, OP);
        assertTrue(p.size() <= HelpText.MAX_LINES, "lines " + p.size());
        String t = text(p);
        assertTrue(t.contains("/orbital give <player> <weapon|tool> [variant] [amount]"), t);
        // two sections: the weapons' examples under "Weapons:", the tools' under "Tools:"
        List<String> lines = p.stream().map(HelpText.Line::plain).toList();
        int w = lines.indexOf("Weapons:"), tl = lines.indexOf("Tools:");
        assertTrue(w > 0 && tl > w, lines.toString());
        String weaponPart = String.join("\n", lines.subList(w, tl)), toolPart = String.join("\n", lines.subList(tl, lines.size()));
        for (String id : List.of("nuke", "stab", "wolf", "railgun", "wither", "boss")) {
            assertTrue(weaponPart.contains("/orbital give toprakeker " + id), id + " in Weapons: " + weaponPart);
        }
        for (String id : List.of("mafia", "thorns", "nullTotem", "stasisTotem", "magazine", "stasis")) {
            assertTrue(toolPart.contains("/orbital give toprakeker " + id), id + " in Tools: " + toolPart);
            assertFalse(weaponPart.contains("/orbital give toprakeker " + id + " "), id + " not in Weapons");
        }
        List<String> s = suggestions(p);
        assertTrue(s.contains("/orbital give toprakeker nuke rings"), s.toString());
        assertTrue(s.contains("/orbital give toprakeker stab star 3"), s.toString());
        assertTrue(s.contains("/orbital give toprakeker wither scatter"), s.toString());
        assertTrue(s.contains("/orbital give toprakeker boss warden"), s.toString());
        assertTrue(s.contains("/orbital give toprakeker wolf"), s.toString());
        assertTrue(s.contains("/orbital give toprakeker thorns <victim>"), s.toString());
        assertTrue(s.contains("/orbital help 2"), s.toString());
    }

    @Test
    void pageTwoExplainsRodsVariantsAndCommands() {
        List<HelpText.Line> p = HelpText.page(2, WEAPONS, OP);
        assertTrue(p.size() <= HelpText.MAX_LINES, "lines " + p.size());
        String t = text(p);
        assertTrue(t.contains("looking at the target"), t);
        assertTrue(t.contains("rod breaks"), t);
        assertTrue(t.contains("several rods"), t);
        assertTrue(t.contains("nuke: default, rings, mushroom, supernova, redstone, compressed"), t);
        assertTrue(t.contains("stab: default, square, circle, wide_circle, star, spiral"), t);
        assertTrue(t.contains("wither: default, scatter"), t);
        assertTrue(t.contains("boss: wither, warden, creaking"), t);
        assertTrue(t.contains("Weapons: wolf, railgun, with variants:"), t);
        assertTrue(t.contains("Tools: mafia, thorns, stasis, stasistotem, nulltotem, magazine"), t);
        List<String> s = suggestions(p);
        assertTrue(s.contains("/orbital strike <pos> <weapon> [variant]"), s.toString());
        assertTrue(s.contains("/oconfig rod vanilla"), s.toString());
        assertTrue(s.contains("/oconfig list"), s.toString());
        assertTrue(s.contains("/orbital rods clear"), s.toString());
        assertTrue(s.contains("/orbital give toprakeker stab star"), s.toString());
        // out-of-range pages clamp
        assertEquals(text(p), text(HelpText.page(9, WEAPONS, OP)));
        assertEquals(text(HelpText.page(1, WEAPONS, OP)), text(HelpText.page(0, WEAPONS, OP)));
    }

    @Test
    void trustedPlayersSeeNoOpCommands() {
        String t = text(HelpText.page(2, WEAPONS, TRUSTED));
        assertFalse(t.contains("/oconfig"), t);
        assertFalse(t.contains("strike <pos>"), t);
        assertFalse(t.contains("rods clear"), t);
        assertTrue(t.contains("/orbital strike crosshair"), t);
        String g = text(HelpText.page(1, WEAPONS, GUEST));
        assertFalse(g.contains("/orbital give"), g);
        assertFalse(g.contains("/oconfig"), g);
        assertTrue(g.contains("/orbital recipes"), g);
    }

    @Test
    void weaponPageShowsVariantsAndOwnSettings() {
        ArsenalConfig cfg = new ArsenalConfig();
        Settings osc = cfg.system(ArsenalSchemas.OSC);
        List<HelpText.Line> p = HelpText.weapon("nuke", "Nuke Shot", osc.schema(), k -> String.valueOf(osc.get(k)), OP);
        assertTrue(p.size() <= HelpText.MAX_LINES, "lines " + p.size());
        String t = text(p);
        assertTrue(t.contains("Variants: default, rings, mushroom, supernova, redstone, compressed"), t);
        assertTrue(t.contains("nuke.type = default"), t);
        assertTrue(t.contains("nuke.size = 10"), t);
        assertFalse(t.contains("stab."), t);
        List<String> s = suggestions(p);
        assertTrue(s.contains("/orbital give toprakeker nuke supernova"), s.toString());
        assertTrue(s.contains("/orbital settings systems osc nuke size "), s.toString());
        // the variant key comes first
        assertTrue(p.get(4).plain().startsWith("  nuke.type"), p.get(4).plain());

        Settings wolf = cfg.system(ArsenalSchemas.WOLF);
        String w = text(HelpText.weapon("wolf", "Orbital Wolf", wolf.schema(), k -> String.valueOf(wolf.get(k)), OP));
        assertTrue(w.contains("No variants."), w);
        assertTrue(w.contains("wolf (Orbital Wolf, weapon)"), w);
        Settings mafia = cfg.system("mafia");
        String m = text(HelpText.weapon("mafia", "Mafia Rod", mafia.schema(), k -> String.valueOf(mafia.get(k)), OP));
        assertTrue(m.contains("mafia (Mafia Rod, tool)"), m);
        assertTrue(w.contains("amount = 150"), w);
    }
}
