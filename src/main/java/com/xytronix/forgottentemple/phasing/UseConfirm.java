package com.xytronix.forgottentemple.phasing;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nonnull;

/**
 * Two-step paid upgrade of a phased station (review F17): the first Use shows the cost, a second Use of the same
 * station for the same level within {@link #WINDOW_MS} pays and upgrades. Vanilla upgrades only from its upgrade page's
 * Upgrade button, never on the first Use. Plain Java, unit tested.
 */
final class UseConfirm {
    static final long WINDOW_MS = 10_000;

    private record Pending(@Nonnull String target, long until) {}

    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();

    /**
     * Whether this Use confirms an upgrade shown before. {@code target} names the station and the level to buy, so a
     * Use of another station, or of the same station after its level changed, shows the cost again.
     */
    boolean confirm(@Nonnull UUID player, @Nonnull String target, long now) {
        Pending last = pending.get(player);
        if (last != null && last.target().equals(target) && now <= last.until()) {
            pending.remove(player);
            return true;
        }
        pending.put(player, new Pending(target, now + WINDOW_MS));
        return false;
    }

    /** The player left or the upgrade could not be paid: the next Use shows the cost again. */
    void forget(@Nonnull UUID player) {
        pending.remove(player);
    }

    @Nonnull
    static String target(int x, int y, int z, @Nonnull String key, int level) {
        return x + " " + y + " " + z + " " + Objects.requireNonNull(key) + " " + level;
    }
}
