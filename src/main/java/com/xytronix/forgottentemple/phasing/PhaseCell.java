package com.xytronix.forgottentemple.phasing;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * One phased look of one block position of the Chapter1 temple. A player whose {@link Phasing#level} for
 * {@code key} is at least {@code minLevel} sees {@code reached}, everyone else sees {@code below}.
 *
 * <p>Several cells may share a position (multi-level stations such as the console: T1/T2/T3): the player sees the
 * {@code reached} look of the cell with the highest satisfied {@code minLevel}, else the {@code below} look of the cell
 * with the lowest {@code minLevel}. The view only swaps a position while the world holds one of that position's known
 * looks (every {@code below} and {@code reached} block of its cells), so a block a builder placed is never hidden. It
 * works in both directions: a world that is already powered still shows unpowered stations to a player who has not
 * powered them.
 */
public record PhaseCell(
        int x,
        int y,
        int z,
        @Nonnull String key,
        int minLevel,
        @Nonnull Look below,
        @Nonnull Look reached) {

    /**
     * A block look: block type key plus optional state ({@code null} = the base type), {@code "Empty"} for air.
     * {@code filler}/{@code rotation} of {@code -1} keep the world's value at that position.
     */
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
