package com.xytronix.forgottentemple.phasing;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Pure decisions of the per-player breach time (no server types, unit tested).
 *
 * <p>Vanilla gives a portal world {@code TimeLimitSeconds + extra(universe flag goblin_breach_duration)} when it is
 * configured ({@code PortalWorldUtils.configurePortalWorld}, identical 0.7.7/pre.7). FT adds the opener's own bonus
 * on top, minus what the universe flag already gave, never less than zero.
 */
final class BreachTime {
    /**
     * How long an accepted summon waits for its portal world to start: the summoned world is spawned right away
     * ({@code PortalDeviceSummonPage.summon} -> {@code spawnInstance}), so this only covers world loading.
     */
    static final long SUMMON_MATCH_NANOS = 30_000_000_000L;

    private BreachTime() {}

    /**
     * Seconds FT adds to a breach: the opener's bonus minus the extra vanilla already applied from the universe flag.
     * Never negative, so FT never shortens a breach and never doubles a bonus the flag already gave.
     */
    static int secondsToAdd(int openerBonus, int alreadyApplied) {
        return Math.max(0, Math.max(0, openerBonus) - Math.max(0, alreadyApplied));
    }

    /** A player who confirmed a portal summon page in a world, waiting for the summoned world to start. */
    record Summon(@Nonnull UUID player, @Nonnull UUID originWorld, long atNanos) {}

    /**
     * Confirmed summons not yet matched to a started portal world, oldest first. Thread-safe: confirmations arrive
     * on network threads, world starts on world threads.
     */
    static final class Summons {
        private final Deque<Summon> pending = new ArrayDeque<>();

        /** A player has one pending summon: a newer confirmation replaces their older one. */
        synchronized void add(@Nonnull Summon summon) {
            pending.removeIf(s -> s.player().equals(summon.player()));
            pending.addLast(summon);
        }

        /**
         * The oldest summon from {@code originWorld} that is at most {@link #SUMMON_MATCH_NANOS} old, removed from the
         * queue; expired entries are dropped. {@code null} if there is none.
         */
        @Nullable
        synchronized UUID take(@Nonnull UUID originWorld, long nowNanos) {
            pending.removeIf(s -> nowNanos - s.atNanos() > SUMMON_MATCH_NANOS);
            for (var it = pending.iterator(); it.hasNext(); ) {
                Summon s = it.next();
                if (s.originWorld().equals(originWorld)) {
                    it.remove();
                    return s.player();
                }
            }
            return null;
        }

        /** Drops a player's pending summon (disconnect). */
        synchronized void forget(@Nonnull UUID player) {
            pending.removeIf(s -> s.player().equals(player));
        }

        synchronized int size() {
            return pending.size();
        }
    }
}
