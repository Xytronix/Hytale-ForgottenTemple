package com.xytronix.forgottentemple.phasing;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nonnull;

final class UseConfirm {
    static final long WINDOW_MS = 10_000;

    private record Pending(@Nonnull String target, long until) {}

    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();

    boolean confirm(@Nonnull UUID player, @Nonnull String target, long now) {
        Pending last = pending.get(player);
        if (last != null && last.target().equals(target) && now <= last.until()) {
            pending.remove(player);
            return true;
        }
        pending.put(player, new Pending(target, now + WINDOW_MS));
        return false;
    }

    void forget(@Nonnull UUID player) {
        pending.remove(player);
    }

    @Nonnull
    static String target(int x, int y, int z, @Nonnull String key, int level) {
        return x + " " + y + " " + z + " " + Objects.requireNonNull(key) + " " + level;
    }
}
