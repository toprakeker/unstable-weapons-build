package com.toprakeker.unstableweapons.common.rod;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GiveArgsTest {

    private static final List<String> NUKES = WeaponVariants.ids("nuke");
    private static final List<String> STABS = WeaponVariants.ids("stab");

    private static GiveArgs nuke(String tail) {
        return GiveArgs.parse(tail, "nuke", NUKES);
    }

    @Test
    void registriesBehindTheVariants() {
        assertEquals(List.of("default", "rings", "mushroom", "supernova", "redstone", "compressed"), NUKES);
        assertEquals(List.of("default", "square", "circle", "wide_circle", "star", "spiral"), STABS);
        assertEquals(List.of("default", "scatter"), WeaponVariants.ids("wither"));
        assertEquals(List.of("wither", "warden", "creaking"), WeaponVariants.ids("boss"));
        assertEquals(List.of(), WeaponVariants.ids("wolf"));
        assertEquals(List.of(), WeaponVariants.ids("railgun"));
        assertEquals("nuke.type", WeaponVariants.key("nuke"));
        assertEquals("stab.type", WeaponVariants.key("stab"));
        assertEquals("type", WeaponVariants.key("wither"));
        assertEquals("type", WeaponVariants.key("boss"));
        assertNull(WeaponVariants.key("mafia"));
    }

    @Test
    void emptyTailIsOneFiniteItem() {
        GiveArgs a = nuke("");
        assertNull(a.error());
        assertNull(a.variant());
        assertEquals(1, a.amount());
        assertFalse(a.infinite());
        assertEquals("", a.overrides());
        assertNull(nuke(null).error());
    }

    @Test
    void variantOnly() {
        GiveArgs a = nuke("rings");
        assertNull(a.error());
        assertEquals("rings", a.variant());
        assertEquals(1, a.amount());
    }

    @Test
    void variantAmountInfiniteOverrides() {
        GiveArgs a = GiveArgs.parse("star 3 infinite stab.depth=10", "stab", STABS);
        assertNull(a.error());
        assertEquals("star", a.variant());
        assertEquals(3, a.amount());
        assertTrue(a.infinite());
        assertEquals("stab.depth=10", a.overrides());
    }

    @Test
    void numberIsAlwaysTheAmountNeverAVariant() {
        GiveArgs a = nuke("3");
        assertNull(a.error());
        assertNull(a.variant());
        assertEquals(3, a.amount());
        // old form: amount then overrides
        GiveArgs b = nuke("1 nuke.size=5");
        assertNull(b.error());
        assertNull(b.variant());
        assertEquals(1, b.amount());
        assertEquals("nuke.size=5", b.overrides());
        // old form with infinite
        GiveArgs c = nuke("2 true nuke.size=5 nuke.delay=0");
        assertNull(c.error());
        assertEquals(2, c.amount());
        assertTrue(c.infinite());
        assertEquals("nuke.size=5 nuke.delay=0", c.overrides());
    }

    @Test
    void infiniteWordsAreNotVariants() {
        GiveArgs a = nuke("infinite");
        assertNull(a.error());
        assertNull(a.variant());
        assertTrue(a.infinite());
        GiveArgs b = nuke("false nuke.size=2");
        assertNull(b.error());
        assertFalse(b.infinite());
        assertEquals("nuke.size=2", b.overrides());
    }

    @Test
    void keyValueFirstIsNotAVariant() {
        GiveArgs a = nuke("nuke.type=rings");
        assertNull(a.error());
        assertNull(a.variant());
        assertEquals("nuke.type=rings", a.overrides());
        assertEquals("rings", WeaponVariants.fromOverrides("nuke", Map.of("nuke.type", "rings")));
    }

    @Test
    void variantsAreCaseInsensitiveAndAcceptDashes() {
        assertEquals("rings", nuke("RINGS").variant());
        assertEquals("wide_circle", GiveArgs.parse("wide-circle 2", "stab", STABS).variant());
        assertEquals("warden", GiveArgs.parse("Warden", "boss", WeaponVariants.ids("boss")).variant());
    }

    @Test
    void unknownVariantListsTheValidOnes() {
        GiveArgs a = nuke("ringz 2");
        assertNotNull(a.error());
        assertTrue(a.error().contains("Unknown nuke variant 'ringz'"), a.error());
        for (String v : NUKES) assertTrue(a.error().contains(v), a.error());
    }

    @Test
    void weaponWithoutVariantsRejectsAWord() {
        GiveArgs a = GiveArgs.parse("rings", "wolf", List.of());
        assertNotNull(a.error());
        assertTrue(a.error().contains("no variants"), a.error());
        GiveArgs b = GiveArgs.parse("4", "wolf", List.of());
        assertNull(b.error());
        assertEquals(4, b.amount());
    }

    @Test
    void amountRangeAndOrder() {
        assertNotNull(nuke("0").error());
        assertNotNull(nuke("65").error());
        assertNotNull(nuke("rings 99999999999999999999").error());
        assertEquals(64, nuke("rings 64").amount());
        // a variant after the amount is a mistake, said clearly
        GiveArgs late = nuke("3 rings");
        assertNotNull(late.error());
        assertTrue(late.error().contains("Expected key=value"), late.error());
    }

    @Test
    void oldTailParserStillWorks() {
        GiveArgs a = GiveArgs.parse("true nuke.size=5");
        assertTrue(a.infinite());
        assertEquals("nuke.size=5", a.overrides());
        assertEquals("nuke.size=5", GiveArgs.parse("nuke.size=5").overrides());
    }

    @Test
    void displayNamesAndLore() {
        assertEquals("Nuke Shot (Rings)", WeaponVariants.displayName("Nuke Shot", "rings"));
        assertEquals("Stab Shot (Wide Circle)", WeaponVariants.displayName("Stab Shot", "wide_circle"));
        assertEquals("Nuke Shot", WeaponVariants.displayName("Nuke Shot", "default"));
        assertEquals("Nuke Shot", WeaponVariants.displayName("Nuke Shot", null));
        assertEquals("Variant: Star", WeaponVariants.loreLine("star"));
        assertNull(WeaponVariants.loreLine(null));
    }

    @Test
    void suggestions() {
        List<String> keys = List.of("nuke.size", "nuke.type");
        GiveArgs.Suggest s = GiveArgs.suggest("", NUKES, keys);
        assertEquals(0, s.start());
        assertTrue(s.options().containsAll(NUKES));
        assertTrue(s.options().contains("1"));
        assertEquals(List.of("rings", "redstone"), GiveArgs.suggest("r", NUKES, keys).options());
        GiveArgs.Suggest afterVariant = GiveArgs.suggest("rings ", NUKES, keys);
        assertEquals(6, afterVariant.start());
        assertFalse(afterVariant.options().contains("mushroom"));
        assertTrue(afterVariant.options().contains("infinite"));
        assertTrue(afterVariant.options().contains("nuke.size="));
        assertEquals(List.of("nuke.size="), GiveArgs.suggest("rings 2 infinite nuke.type=rings nuke.s", NUKES, keys).options());
        assertFalse(GiveArgs.suggest("", List.of(), keys).options().contains("default"));
    }
}
