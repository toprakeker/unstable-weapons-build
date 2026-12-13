package com.toprakeker.unstableweapons.common.global;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.toprakeker.unstableweapons.common.config.ArsenalSchemas;
import com.toprakeker.unstableweapons.common.settings.Feedback;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.settings.SettingsCommands;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ImmortalListTest {

    @Test
    void addRemoveList() {
        Map<String, String> m = new LinkedHashMap<>();
        assertEquals("No immortal players", ImmortalList.describe(m));
        assertTrue(ImmortalList.add(m, "u1", "Alice").ok());
        assertFalse(ImmortalList.add(m, "u1", "Alice2").ok(), "second add reports already immortal");
        assertEquals("Alice2", m.get("u1"), "name refreshed");
        assertTrue(ImmortalList.add(m, "u2", "bob").ok());
        assertEquals("Immortal players (2): Alice2, bob", ImmortalList.describe(m));
        assertEquals(List.of("Alice2", "bob"), ImmortalList.names(m));
        assertFalse(ImmortalList.remove(m, "carol").ok());
        assertTrue(ImmortalList.remove(m, "BOB").ok(), "names match case-insensitively");
        assertTrue(ImmortalList.remove(m, "u1").ok(), "uuid works too");
        assertTrue(m.isEmpty());
        assertFalse(ImmortalList.remove(m, null).ok());
    }

    @Test
    void oconfigGlobalKeysAsCommands() throws CommandSyntaxException {
        Settings global = ArsenalSchemas.GLOBAL.create();
        List<String> errors = new ArrayList<>();
        Feedback<Object> fb = new Feedback<>() {
            public void ok(Object s, String m) { }
            public void fail(Object s, String m) { errors.add(m); }
            public void info(Object s, String m) { }
        };
        CommandDispatcher<Object> d = new CommandDispatcher<>();
        LiteralArgumentBuilder<Object> root = LiteralArgumentBuilder.literal("oconfig");
        SettingsCommands.attach(root, ArsenalSchemas.GLOBAL, c -> global, fb, c -> { });
        d.register(root);
        Object src = new Object();
        assertEquals(1, d.execute("oconfig performanceMode enabled", src));
        assertEquals(1, d.execute("oconfig orbitalOwnership on", src));
        assertEquals(1, d.execute("oconfig pearl disappear true", src));
        assertEquals(1, d.execute("oconfig death kick enabled", src));
        assertEquals(1, d.execute("oconfig death sound disabled", src));
        assertEquals(1, d.execute("oconfig messages proximity enabled", src));
        assertEquals(1, d.execute("oconfig messages proximity range 12.5", src));
        assertTrue(global.getBool("performanceMode") && global.getBool("orbitalOwnership")
                && global.getBool("pearl.disappear") && global.getBool("death.kick") && !global.getBool("death.sound")
                && global.getBool("messages.proximity"));
        assertEquals(12.5, global.getDouble("messages.proximity.range"));
        assertEquals(0, d.execute("oconfig pearl disappear maybe", src));
        assertEquals(1, errors.size());
        assertSyntax(d, "oconfig messages proximity range -1", src, true);
        assertSyntax(d, "oconfig messages proximity range abc", src, true);
        assertSyntax(d, "oconfig performanceMode", src, false); // shows the value
        assertEquals(1, d.execute("oconfig reset", src));
        assertFalse(global.getBool("performanceMode"));
        assertEquals(50.0, global.getDouble("messages.proximity.range"));
        assertTrue(global.getBool("death.sound"));
        var sugg = d.getCompletionSuggestions(d.parse("oconfig death kick ", src)).join();
        assertEquals(List.of("disabled", "enabled"), sugg.getList().stream().map(s -> s.getText()).sorted().toList());
    }

    private static void assertSyntax(CommandDispatcher<Object> d, String cmd, Object src, boolean expectThrow) {
        boolean threw = false;
        try {
            d.execute(cmd, src);
        } catch (CommandSyntaxException e) {
            threw = true;
        }
        assertEquals(expectThrow, threw, cmd);
    }
}
