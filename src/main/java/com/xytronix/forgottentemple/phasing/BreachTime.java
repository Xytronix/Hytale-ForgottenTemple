package com.xytronix.forgottentemple.phasing;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

final class BreachTime {
    static final long SUMMON_MATCH_NANOS = 30_000_000_000L;

    private BreachTime() {}

    static int secondsToAdd(int openerBonus, int alreadyApplied) {
        return Math.max(0, Math.max(0, openerBonus) - Math.max(0, alreadyApplied));
    }

    record Summon(@Nonnull UUID player, @Nonnull UUID originWorld, long atNanos) {}

    static final class Summons {
        private final Deque<Summon> pending = new ArrayDeque<>();

        synchronized void add(@Nonnull Summon summon) {
            pending.removeIf(s -> s.player().equals(summon.player()));
            pending.addLast(summon);
        }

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

        synchronized void forget(@Nonnull UUID player) {
            pending.removeIf(s -> s.player().equals(player));
        }

        synchronized int size() {
            return pending.size();
        }
    }
}
