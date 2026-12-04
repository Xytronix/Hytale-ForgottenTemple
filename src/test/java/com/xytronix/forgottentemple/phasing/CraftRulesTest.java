package com.xytronix.forgottentemple.phasing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.xytronix.forgottentemple.phasing.CraftRules.Verdict;
import java.util.Map;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

class CraftRulesTest {
    private static final String[] SET_A = {"goblin_lab_power", "goblin_lab_recipe_a"};
    private static final String[] POWER = {"goblin_lab_power"};

    private static ToIntFunction<String> levels(Map<String, Integer> map) {
        return key -> map.getOrDefault(key, 0);
    }

    @Test
    void recipeSetIsThePlayersOwn() {
        assertEquals(Verdict.NEEDS_POWER, CraftRules.check(SET_A, 0, 1, levels(Map.of())));
        assertEquals(Verdict.NEEDS_RECIPE_SET, CraftRules.check(SET_A, 0, 1, levels(Map.of("goblin_lab_power", 1))));
        assertEquals(
                Verdict.ALLOW,
                CraftRules.check(SET_A, 0, 1, levels(Map.of("goblin_lab_power", 1, "goblin_lab_recipe_a", 1))));
        assertEquals(
                Verdict.NEEDS_RECIPE_SET,
                CraftRules.check(SET_A, 0, 1, levels(Map.of("goblin_lab_power", 1, "goblin_lab_recipe_b", 1))));
    }

    @Test
    void unphasedTagsAndNoTagsStayVanilla() {
        assertEquals(Verdict.ALLOW, CraftRules.check(null, 0, 1, levels(Map.of())));
        assertEquals(Verdict.ALLOW, CraftRules.check(new String[] {"some_mod_tag"}, 0, 1, levels(Map.of())));
        assertEquals(Verdict.ALLOW, CraftRules.check(POWER, 0, 1, levels(Map.of("goblin_lab_power", 1))));
    }

    @Test
    void tierAboveThePlayersTierIsRefused() {
        assertEquals(Verdict.NEEDS_TIER, CraftRules.check(null, 2, 1, levels(Map.of())));
        assertEquals(Verdict.ALLOW, CraftRules.check(null, 2, 2, levels(Map.of())));
    }

    @Test
    void benchTierUsesTheVanillaEntryEncoding() {
        // Goblin bench: offset 1, no augment levels. Entry 1 = repaired bench, tier 1; entry 2 = tier 2.
        assertEquals(1, CraftRules.playerTier(0, 1, 0));
        assertEquals(1, CraftRules.playerTier(1, 1, 0));
        assertEquals(2, CraftRules.playerTier(2, 1, 0));
        assertEquals(2, CraftRules.levelForTier(2, 1, 0));
        assertEquals(3, CraftRules.playerTier(CraftRules.levelForTier(3, 0, 1), 0, 1));
    }

    @Test
    void missingSetNamesTheSet() {
        assertEquals("goblin_lab_recipe_a", CraftRules.missingSet(SET_A, levels(Map.of("goblin_lab_power", 1))));
        assertNull(CraftRules.missingSet(POWER, levels(Map.of())));
        assertEquals("A", CraftRules.setName("goblin_lab_recipe_a"));
    }

    @Test
    void worldUnlockRaisesOnlyGeneratorAndRecipeSets() {
        assertEquals(1, CraftRules.unlockLevel("goblin_lab_power", 0, 1));
        assertEquals(1, CraftRules.unlockLevel("goblin_lab_recipe_c", 0, 1));
        assertEquals(-1, CraftRules.unlockLevel("goblin_lab_recipe_c", 1, 1));
        assertEquals(-1, CraftRules.unlockLevel("goblin_lab_teleporter", 0, 1));
        assertEquals(-1, CraftRules.unlockLevel("goblin_breach_duration", 0, 3));
        assertEquals(-1, CraftRules.unlockLevel("goblin_lab_bench", 0, 0));
        assertEquals(-1, CraftRules.unlockLevel(null, 0, 1));
    }

    @Test
    void unlockRecordLinesParse() {
        assertEquals(
                Map.entry("4966 162 5042 goblin_lab_recipe_a", 0),
                CraftWorldUnlock.parse("4966 162 5042 goblin_lab_recipe_a 0"));
        assertNull(CraftWorldUnlock.parse("garbage"));
        assertNull(CraftWorldUnlock.parse("a b c key 1"));
    }

    @Test
    void sharedUpgradeAfterRestoreIsToldApartByTheBlockState() {
        // generator: level 1 has State "On", level 0 none. FT's raise leaves the block plain; a vanilla upgrade shows On.
        org.junit.jupiter.api.Assertions.assertFalse(CraftWorldUnlock.upgradedSince(null, null, "On"));
        org.junit.jupiter.api.Assertions.assertFalse(CraftWorldUnlock.upgradedSince("default", null, "On"));
        org.junit.jupiter.api.Assertions.assertTrue(CraftWorldUnlock.upgradedSince("On", null, "On"));
        // levels without a state of their own cannot be told apart: lowered as before
        org.junit.jupiter.api.Assertions.assertFalse(CraftWorldUnlock.upgradedSince("On", "On", "On"));
        org.junit.jupiter.api.Assertions.assertFalse(CraftWorldUnlock.upgradedSince(null, null, null));
    }
}
