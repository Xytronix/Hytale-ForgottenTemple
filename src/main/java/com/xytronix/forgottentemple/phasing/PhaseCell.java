package com.xytronix.forgottentemple.phasing;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public record PhaseCell(
        int x,
        int y,
        int z,
        @Nonnull String key,
        int minLevel,
        @Nonnull Look below,
        @Nonnull Look reached) {

    public record Look(@Nonnull String block, @Nullable String state, int filler, int rotation) {
        public static Look of(@Nonnull String block, @Nullable String state) {
            return new Look(block, state, -1, -1);
        }

        public static Look empty() {
            return new Look("Empty", null, 0, 0);
        }

        public boolean isEmpty() {
            return "Empty".equals(block);
        }
    }
}
