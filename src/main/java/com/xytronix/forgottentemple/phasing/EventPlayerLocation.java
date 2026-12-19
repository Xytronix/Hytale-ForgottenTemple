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

public class EventPlayerLocation extends WildernessLocation {
    public static final String ID = "ForgottenTemple_PlayerLocation";

    public enum Mode {
        Owner,
        Powered
    }

    private final Mode mode;

    @Nullable
    private volatile UUID owner;

    @Nullable
    private Set<UUID> targets;

    EventPlayerLocation(@Nonnull Config config, @Nonnull Mode mode, @Nullable UUID owner) {
        this.config = config;
        this.mode = mode;
        this.owner = owner;
    }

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
                return Set.of(who);
            }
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
