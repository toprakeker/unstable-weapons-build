package com.toprakeker.unstableweapons.common.settings;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.toprakeker.unstableweapons.common.config.ArsenalConfig;
import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SettingsTest {

    @Test
    void getSetAndValidate() {
        Settings osc = ArsenalSchemas.SYSTEMS.get("osc").create();
        assertEquals(10, osc.getInt("nuke.size"));
        assertNull(osc.set("nuke.size", "5"));
        assertEquals(5, osc.getInt("nuke.size"));
        assertNotNull(osc.set("nuke.size", "99"));
        assertEquals(5, osc.getInt("nuke.size"), "rejected value leaves the old one");
        assertNotNull(osc.set("nuke.type", "nope"));
        assertNull(osc.set("nuke.type", "DEFAULT"));
        assertEquals("default", osc.getString("nuke.type"));
        assertNull(osc.set("multi-dimensional", "disabled"));
        assertFalse(osc.getBool("multi-dimensional"));
        assertEquals("disabled", osc.format("multi-dimensional"));
    }

    @Test
    void configRoundTripAndTolerantLoad() {
        ArsenalConfig a = new ArsenalConfig();
        a.global().set("rod.delay", "2");
        a.system("withercannon").set("type", "scatter");
        Map<String, Object> tree = a.toTree();
        ArsenalConfig b = new ArsenalConfig();
        assertTrue(b.fromTree(tree).isEmpty());
        assertEquals(2.0, b.global().getDouble("rod.delay"));
        assertEquals("scatter", b.system("withercannon").getString("type"));

        Map<String, Object> osc = new LinkedHashMap<>();
        osc.put("nuke.size", 7.0); // JSON numbers arrive as doubles
        osc.put("nuke.fuse", "abc");
        osc.put("bogus", 1);
        Map<String, Object> root = Map.of("systems", Map.of("osc", osc));
        ArsenalConfig c = new ArsenalConfig();
        List<String> w = c.fromTree(root);
        assertEquals(7, c.system("osc").getInt("nuke.size"));
        assertEquals(80, c.system("osc").getInt("nuke.fuse"));
        assertEquals(2, w.size(), w.toString());
    }

    @Test
    void overridesOnTop() {
        Settings osc = ArsenalSchemas.SYSTEMS.get("osc").create();
        Settings o = osc.withOverrides(Map.of("nuke.size", 3, "bogus", 1, "nuke.fuse", "x"));
        assertEquals(3, o.getInt("nuke.size"));
        assertEquals(80, o.getInt("nuke.fuse"));
        assertEquals(10, osc.getInt("nuke.size"), "original untouched");
    }

    @Test
    void brigadierTreeFromDottedKeys() throws CommandSyntaxException {
        List<String> out = new ArrayList<>();
        Feedback<Object> fb = new Feedback<>() {
            public void ok(Object s, String m) { out.add("ok:" + m); }
            public void fail(Object s, String m) { out.add("fail:" + m); }
            public void info(Object s, String m) { out.add("info:" + m); }
        };
        Settings global = ArsenalSchemas.GLOBAL.create();
        int[] saves = {0};
        CommandDispatcher<Object> d = new CommandDispatcher<>();
        LiteralArgumentBuilder<Object> root = LiteralArgumentBuilder.literal("oconfig");
        SettingsCommands.attach(root, ArsenalSchemas.GLOBAL, c -> global, fb, c -> saves[0]++);
        d.register(root);
        Object src = new Object();
        d.execute("oconfig messages proximity enabled", src);
        d.execute("oconfig messages proximity range 64", src);
        assertThrows(CommandSyntaxException.class, () -> d.execute("oconfig rod.delay 1", src));
        d.execute("oconfig rod delay 2", src);
        d.execute("oconfig rod", src); // shows the value
        assertEquals(1, d.execute("oconfig rod vanilla", src));
        assertEquals(0, d.execute("oconfig rod nope", src));
        assertTrue(out.get(out.size() - 1).startsWith("fail:"), out.toString());
        assertTrue(global.getBool("messages.proximity"));
        assertEquals(64.0, global.getDouble("messages.proximity.range"));
        assertEquals(2.0, global.getDouble("rod.delay"));
        assertEquals(4, saves[0]);
    }
}
