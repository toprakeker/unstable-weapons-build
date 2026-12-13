package com.toprakeker.unstableweapons.common.rod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.toprakeker.unstableweapons.common.settings.Feedback;
import com.toprakeker.unstableweapons.common.settings.SettingsCommands;
import com.toprakeker.unstableweapons.common.settings.SettingsSchema;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PlayerProfileTest {

    private static final SettingsSchema SCHEMA = PlayerProfile.schema(List.of("nuke", "stab", "wither"));

    @Test
    void defaults() {
        PlayerProfile p = new PlayerProfile(SCHEMA);
        assertTrue(p.feedback());
        assertNull(p.displayName("nuke"));
        assertNull(p.displayName("unknownweapon"));
    }

    @Test
    void settingsAreValidated() {
        PlayerProfile p = new PlayerProfile(SCHEMA);
        assertNotNull(p.settings().set("durability.nuke", "4"), "uses live in the weapon system, not here");
        assertNotNull(p.settings().set("feedback", "maybe"));
        assertNull(p.settings().set("displayName.stab", "Big Stab"));
        assertEquals("Big Stab", p.displayName("stab"));
        assertNull(p.settings().set("feedback", "off"));
        assertFalse(p.feedback());
    }

    @Test
    void presetsSaveApplyRemove() {
        PlayerProfile p = new PlayerProfile(SCHEMA);
        p.settings().set("feedback", "off");
        p.settings().set("displayName.nuke", "Sun");
        assertNull(p.savePreset("Big", Map.of("osc", Map.of("nuke.size", 20))));
        assertNotNull(p.savePreset("bad name!", Map.of()));
        p.settings().reset();
        assertTrue(p.feedback());
        PlayerProfile.Preset got = p.applyPreset("big");
        assertNotNull(got);
        assertFalse(p.feedback());
        assertEquals("Sun", p.displayName("nuke"));
        assertEquals(20, got.systems().get("osc").get("nuke.size"));
        assertEquals(List.of("big"), p.presetNames());
        assertTrue(p.removePreset("BIG"));
        assertFalse(p.removePreset("big"));
        assertNull(p.applyPreset("big"));
    }

    @Test
    void roundTrip() {
        PlayerProfile p = new PlayerProfile(SCHEMA);
        p.settings().set("feedback", "off");
        p.settings().set("displayName.stab", "Pointy");
        p.savePreset("a", Map.of("osc", Map.of("nuke.size", 5)));
        PlayerProfile q = new PlayerProfile(SCHEMA);
        q.load(p.toMap());
        assertFalse(q.feedback());
        assertEquals("Pointy", q.displayName("stab"));
        assertEquals(List.of("a"), q.presetNames());
        assertEquals("5", String.valueOf(q.applyPreset("a").systems().get("osc").get("nuke.size")));
        q.load(null);
        assertTrue(q.feedback());
        assertTrue(q.presetNames().isEmpty());
    }

    @Test
    void personalSettingsTreeMatchesTheCommandGrammar() throws Exception {
        PlayerProfile p = new PlayerProfile(SCHEMA);
        List<String> said = new ArrayList<>();
        Feedback<Object> fb = new Feedback<>() {
            @Override
            public void ok(Object src, String message) {
                said.add("ok " + message);
            }

            @Override
            public void fail(Object src, String message) {
                said.add("fail " + message);
            }

            @Override
            public void info(Object src, String message) {
                said.add(message);
            }
        };
        LiteralArgumentBuilder<Object> settings = LiteralArgumentBuilder.literal("settings");
        SettingsCommands.attach(settings, SCHEMA, c -> p.settings(), fb, c -> { });
        CommandDispatcher<Object> d = new CommandDispatcher<>();
        d.register(LiteralArgumentBuilder.<Object>literal("orbital").then(settings));
        d.execute("orbital settings displayName nuke Big Bang", new Object());
        assertEquals("Big Bang", p.displayName("nuke"));
        d.execute("orbital settings feedback off", new Object());
        assertFalse(p.feedback());
        d.execute("orbital settings reset", new Object());
        assertTrue(p.feedback());
        assertNull(p.displayName("nuke"));
        said.clear();
        d.execute("orbital settings list", new Object());
        assertTrue(said.stream().anyMatch(s -> s.startsWith("feedback = enabled")), said.toString());
        assertTrue(said.stream().anyMatch(s -> s.startsWith("displayName.wither = ")), said.toString());
    }
}
