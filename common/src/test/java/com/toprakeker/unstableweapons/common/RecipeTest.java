package com.toprakeker.unstableweapons.common;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class RecipeTest {

    @Test
    void parsesTheTosDefaults() {
        List<Recipe.Ingredient> r = Recipe.parse("minecraft:tnt*16, netherite_block*1,minecraft:redstone_block");
        assertEquals(List.of(new Recipe.Ingredient("minecraft:tnt", 16), new Recipe.Ingredient("minecraft:netherite_block", 1),
                new Recipe.Ingredient("minecraft:redstone_block", 1)), r);
        assertEquals("x16 Tnt, x1 Netherite Block, x1 Redstone Block", Recipe.describe(r));
    }

    @Test
    void rejectsGarbage() {
        assertNull(Recipe.parse(""));
        assertNull(Recipe.parse("minecraft:tnt*x"));
        assertNull(Recipe.parse("minecraft:tnt*0"));
    }
}
