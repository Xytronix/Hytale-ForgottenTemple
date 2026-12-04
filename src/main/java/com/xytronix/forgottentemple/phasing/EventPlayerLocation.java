package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.builtin.adventure.wilderness.component.Wilderness;
import com.hypixel.hytale.builtin.adventure.wilderness.component.WildernessLocation;
import com.hypixel.hytale.builtin.adventure.worldevents.condition.location.EventLocation;
import com.hypixel.hytale.builtin.adventure.worldevents.util.Vector3iList;
import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.codec.codecs.EnumCodec;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * FT world event location ({@code ForgottenTemple_PlayerLocation}): vanilla {@link WildernessLocation} (same config
 * keys, same candidate search, inherited on both Hytale lines) whose player pick is restricted while phasing is on.
 * Mode {@code Owner}: only the player the event belongs to (first generator power, or the per-player copy's player);
 * no candidates while that player is not in the world, so the LocationCondition retries. Mode {@code Powered}: a random
 * player who powered their own generator; when no such player is in the world, any player (vanilla). With phasing off,
 * outside the main (default) world, or without a known owner, the pick is exactly the vanilla random player.
 */
public class EventPlayerLocation extends WildernessLocation {
    public static final String ID = "ForgottenTemple_PlayerLocation";

    public enum Mode {
        Owner,
        Powered
    }

    private final Mode mode;

    /** The player a per-player copy belongs to; set at build, or after a load rebuild ({@link #bindOwner}). */
    @Nullable
    private volatile UUID owner;

    /** The players this search may pick, {@code null} for the vanilla random pick. Only set during {@link #find}. */
    @Nullable
    private Set<UUID> targets;

    EventPlayerLocation(@Nonnull Config config, @Nonnull Mode mode, @Nullable UUID owner) {
        this.config = config;
        this.mode = mode;
        this.owner = owner;
    }

    /**
     * A saved per-player copy was rebuilt from its asset on load (no owner known at build time): gives it its owner
     * back. Returns whether this location now searches for {@code player}.
     */
    boolean bindOwner(@Nonnull UUID player) {
        if (mode != Mode.Owner) {
            return false;
        }
        owner = player;
        return true;
    }

    @Nonnull
    @Override
    public CompletableFuture<Vector3iList> find(@Nonnull Store<EntityStore> store) {
        World world = store.getExternalData().getWorld();
        targets = targets(world);
        try {
            return super.find(store);
        } finally {
            targets = null;
        }
    }

    @Nullable
    private Set<UUID> targets(@Nonnull World world) {
        if (!Phasing.isEnabled() || world != Universe.get().getDefaultWorld()) {
            return null;
        }
        Set<UUID> present = new HashSet<>();
        for (PlayerRef player : world.getPlayerRefs()) {
            present.add(player.getUuid());
        }
        if (mode == Mode.Owner) {
            UUID who = owner != null ? owner : PhasedEvents.firstOwner();
            if (who != null && (owner != null || present.contains(who) || Universe.get().getPlayer(who) != null)) {
                // The owner is in the main world, or online elsewhere (e.g. still in the temple): no other
                // candidates, the LocationCondition retries until they are back in the main world.
                return Set.of(who);
            }
            // Review 2 N3: the global first breach must not wait forever for an owner who left the server. Then it
            // goes to a player in the main world who powered their generator, else (null) vanilla's random player.
            // A per-player copy (owner set) keeps the strict owner rule.
            return PhasedEvents.poweredAmong(present);
        }
        return PhasedEvents.poweredAmong(present);
    }

    @Override
    protected void collectWilderness(
            @Nonnull ArchetypeChunk<EntityStore> table, @Nonnull CommandBuffer<EntityStore> buffer) {
        Set<UUID> allowed = targets;
        if (allowed == null) {
            super.collectWilderness(table, buffer);
            return;
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < table.size(); ++i) {
            PlayerRef player = table.getComponent(i, PlayerRef.getComponentType());
            if (player == null || !allowed.contains(player.getUuid())) {
                continue;
            }
            int score = random.nextInt();
            if (score <= selectedBestScore) {
                continue;
            }
            Wilderness wilderness = table.getComponent(i, Wilderness.getComponentType());
            if (wilderness == null || wilderness.empty()) {
                continue;
            }
            selected = wilderness;
            selectedBestScore = score;
        }
    }

    /**
     * Vanilla {@link WildernessLocation.Config} keys plus {@code Mode} and {@code ReleaseMaxVerticalDistance}. One FT
     * asset serves both lines, but the vanilla stage files differ: pre.7 uses the heightmap fit ({@code FitToHeightmap},
     * unknown to 0.7.7, which only logs an unused key) with a larger vertical range; on 0.7.7 the release value replaces
     * {@code MaxVerticalDistance} so the search equals the 0.7.7 vanilla stage.
     */
    public static class Config extends WildernessLocation.Config {
        public static final BuilderCodec<Config> CODEC = BuilderCodec.builder(
                        Config.class, Config::new, WildernessLocation.Config.CODEC)
                .append(
                        new KeyedCodec<>("Mode", new EnumCodec<>(Mode.class)),
                        (self, value) -> self.mode = value,
                        self -> self.mode)
                .add()
                .append(
                        new KeyedCodec<>("ReleaseMaxVerticalDistance", Codec.INTEGER),
                        (self, value) -> self.releaseMaxVerticalDistance = value,
                        self -> self.releaseMaxVerticalDistance)
                .add()
                .afterDecode(Config::applyRelease)
                .build();

        protected Mode mode = Mode.Owner;

        @Nullable
        protected Integer releaseMaxVerticalDistance;

        private void applyRelease() {
            if (releaseMaxVerticalDistance != null && !HAS_HEIGHTMAP_FIT) {
                maxVerticalDistance = Math.max(minVerticalDistance, Math.abs(releaseMaxVerticalDistance));
            }
        }

        @Nonnull
        @Override
        public EventLocation create() {
            if (minDistanceSq < 0 || maxDistanceSq < 0) {
                throw new IllegalStateException("EventPlayerLocation.Config not fully decoded");
            }
            return new EventPlayerLocation(this, mode, PhasedEvents.pendingOwner());
        }
    }

    /** 0.8.0-pre.7 added {@code WildernessLocation.Config.fitToHeightmap}; 0.7.7 has no such field. */
    static final boolean HAS_HEIGHTMAP_FIT = hasField(WildernessLocation.Config.class, "fitToHeightmap");

    private static boolean hasField(Class<?> type, String name) {
        try {
            type.getDeclaredField(name);
            return true;
        } catch (NoSuchFieldException | LinkageError missing) {
            return false;
        }
    }
}
