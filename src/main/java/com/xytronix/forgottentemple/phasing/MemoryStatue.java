package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.builtin.adventure.memories.component.PlayerMemories;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.DelayedEntitySystem;
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public final class MemoryStatue {
    public static final String KEY = "ft_memories";

    private static final Map<UUID, Integer> LEVELS = new ConcurrentHashMap<>();

    private MemoryStatue() {}

    static void register(@Nonnull JavaPlugin plugin) {
        Phasing.registerLevelProvider(KEY, player -> LEVELS.getOrDefault(player, 0));
        plugin.getEntityStoreRegistry().registerSystem(new Tracker());
        plugin.getEventRegistry()
                .registerGlobal(
                        PlayerDisconnectEvent.class,
                        event -> LEVELS.remove(event.getPlayerRef().getUuid()));
    }

    @Nonnull
    static List<PhaseCell> cells() {
        return List.of();
    }

    static int level(@Nullable PlayerMemories memories) {
        if (memories == null || memories.getMemoriesCapacity() <= 0) {
            return 0;
        }
        return 1 + memories.getRecordedMemories().size();
    }

    static boolean update(@Nonnull UUID player, int level) {
        Integer old = level == 0 ? LEVELS.remove(player) : LEVELS.put(player, level);
        return (old == null ? 0 : old) != level;
    }

    private static final class Tracker extends DelayedEntitySystem<EntityStore> {
        private final Query<EntityStore> query = PlayerRef.getComponentType();

        Tracker() {
            super(1f);
        }

        @Nonnull
        @Override
        public Query<EntityStore> getQuery() {
            return query;
        }

        @Override
        public void tick(
                float dt,
                int index,
                @Nonnull ArchetypeChunk<EntityStore> chunk,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> commandBuffer) {
            if (!Phasing.isActive(store.getExternalData().getWorld())) {
                return;
            }
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            if (player == null) {
                return;
            }
            PlayerMemories memories = chunk.getComponent(index, PlayerMemories.getComponentType());
            if (update(player.getUuid(), level(memories)) && !cells().isEmpty()) {
                PhasingView.refresh(player);
            }
        }
    }
}
