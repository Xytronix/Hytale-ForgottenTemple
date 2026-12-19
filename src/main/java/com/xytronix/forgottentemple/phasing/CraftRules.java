package com.xytronix.forgottentemple.phasing;

import java.util.Locale;
import java.util.function.ToIntFunction;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

final class CraftRules {
    private CraftRules() {}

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

    static int playerTier(int playerLevel, int offset, int maxLevel) {
        return Math.max(1, playerLevel - offset - maxLevel + 1);
    }

    static int levelForTier(int tier, int offset, int maxLevel) {
        return offset + maxLevel + tier - 1;
    }

    @Nonnull
    static String setName(@Nonnull String tag) {
        String prefix = "goblin_lab_recipe_";
        return tag.startsWith(prefix) && tag.length() == prefix.length() + 1
                ? tag.substring(prefix.length()).toUpperCase(Locale.ROOT)
                : tag;
    }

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

    static int unlockLevel(@Nullable String key, int currentLevel, int maxLevel) {
        if (key == null || maxLevel <= 0 || currentLevel >= maxLevel) {
            return -1;
        }
        return LabStations.POWER.equals(key) || key.startsWith("goblin_lab_recipe_") && Phasing.isPhasedKey(key)
                ? maxLevel
                : -1;
    }
}
