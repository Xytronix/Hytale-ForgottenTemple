package com.xytronix.forgottentemple.phasing;

import java.util.Locale;
import java.util.function.ToIntFunction;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Pure crafting decisions of the per-player Goblin bench (no server types, unit tested). A recipe requirement for the
 * bench the player crafts at passes for that player when every required augment tag that a phased station grants is
 * the player's own (tag {@code goblin_lab_recipe_a} = the player's {@code goblin_lab_recipe_a} level &gt;= 1, tag
 * {@code goblin_lab_power} = the player's generator) and the requirement's tier is at most the player's own bench tier.
 * Tags no phased station grants stay vanilla (the world decides them).
 */
final class CraftRules {
    private CraftRules() {}

    /** Why a requirement does not pass for a player. */
    enum Verdict {
        ALLOW,
        NEEDS_POWER,
        NEEDS_RECIPE_SET,
        NEEDS_TIER
    }

    @Nonnull
    static Verdict check(
            @Nullable String[] requiredTags,
            int requiredTier,
            int playerTier,
            @Nonnull ToIntFunction<String> playerLevel) {
        if (requiredTags != null) {
            for (String tag : requiredTags) {
                if (LabStations.POWER.equals(tag) && playerLevel.applyAsInt(tag) < 1) {
                    return Verdict.NEEDS_POWER;
                }
            }
            if (missingSet(requiredTags, playerLevel) != null) {
                return Verdict.NEEDS_RECIPE_SET;
            }
        }
        return requiredTier > playerTier ? Verdict.NEEDS_TIER : Verdict.ALLOW;
    }

    /**
     * The player's bench tier from their {@code goblin_lab_bench} entry. Vanilla stores the bench's native tier in the
     * same progression entry after the augment levels: entry = offset + maxLevel + (tier - 1)
     * ({@code AugmentBlocksPlugin.onBenchTierUpgraded}). Tier 1 is the base every player has.
     */
    static int playerTier(int playerLevel, int offset, int maxLevel) {
        return Math.max(1, playerLevel - offset - maxLevel + 1);
    }

    /** The progression entry for a tier (inverse of {@link #playerTier}). */
    static int levelForTier(int tier, int offset, int maxLevel) {
        return offset + maxLevel + tier - 1;
    }

    /** The recipe set letter of a tag ({@code goblin_lab_recipe_b} -&gt; {@code B}), or the tag itself. */
    @Nonnull
    static String setName(@Nonnull String tag) {
        String prefix = "goblin_lab_recipe_";
        return tag.startsWith(prefix) && tag.length() == prefix.length() + 1
                ? tag.substring(prefix.length()).toUpperCase(Locale.ROOT)
                : tag;
    }

    /** The first phased recipe-set tag (not power) the player lacks, or null. */
    @Nullable
    static String missingSet(@Nullable String[] requiredTags, @Nonnull ToIntFunction<String> playerLevel) {
        if (requiredTags == null) {
            return null;
        }
        for (String tag : requiredTags) {
            if (tag != null
                    && !LabStations.POWER.equals(tag)
                    && Phasing.isPhasedKey(tag)
                    && playerLevel.applyAsInt(tag) < 1) {
                return tag;
            }
        }
        return null;
    }

    /** One line for the player, why the craft was refused. */
    @Nonnull
    static String message(@Nonnull Verdict verdict, @Nullable String missingSet, int requiredTier) {
        return switch (verdict) {
            case NEEDS_POWER -> "Power your own generator first to craft this.";
            case NEEDS_RECIPE_SET ->
                "You have not repaired recipe set " + (missingSet == null ? "" : setName(missingSet) + " ")
                        + "yet. Repair it to craft this.";
            case NEEDS_TIER -> "Your Goblin bench is below tier " + requiredTier + " for this recipe.";
            case ALLOW -> "";
        };
    }

    /**
     * World unlock decision for one lab augment block: the level FT sets while phasing is active, or -1 to leave it.
     * Only the generator and the recipe sets are raised (their tags gate the bench); a block already at max is left.
     */
    static int unlockLevel(@Nullable String key, int currentLevel, int maxLevel) {
        if (key == null || maxLevel <= 0 || currentLevel >= maxLevel) {
            return -1;
        }
        return LabStations.POWER.equals(key) || key.startsWith("goblin_lab_recipe_") && Phasing.isPhasedKey(key)
                ? maxLevel
                : -1;
    }
}
