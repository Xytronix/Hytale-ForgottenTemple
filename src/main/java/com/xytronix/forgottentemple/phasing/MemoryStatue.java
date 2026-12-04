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

/**
 * Memory statue under phasing. Memories work as in vanilla and phasing does not change them: collecting is per player
 * (each player carries the memories they caught in their {@code PlayerMemories}); recording them at the statue
 * ({@code MemoriesPlugin.recordPlayerMemories}) moves them into one universe-wide pool, the universe resource
 * {@code RecordedMemories}; the server-wide memories level ({@code MemoriesPlugin.getMemoriesLevel}, thresholds
 * 10/25/50/100/200 for levels 2-6) comes from that pool and gates crafting recipes for everyone (level 5 unlocks the
 * Portal Device and the portal keys). Checked in the official source on 0.7.7, pre.7 and pre.8.
 *
 * <p>The statue block itself ({@code Bench_Memories}) has no block states and no server code changes its look
 * ({@code MemoriesPage} Record has only a TODO for it, memories/page/MemoriesPage.java), so there is nothing to phase:
 * {@link #cells()} is empty.
 *
 * <p>{@value #KEY} is not progress. It only mirrors what a player currently carries, for {@link Phasing#level}: 0 = the
 * player never unlocked the statue (no {@code PlayerMemories} or capacity 0), else 1 + the memories the player carries
 * and has not recorded yet ({@code PlayerMemories.getRecordedMemories} is the carried set, despite its name). It drops
 * to 1 when the player records at the statue. The shared pool and its level are never read or changed here. A 1 s
 * system in the temple world tracks it from each player's component (no public memories event exists on either line).
 */
public final class MemoryStatue {
    public static final String KEY = "ft_memories";

    private static final Map<UUID, Integer> LEVELS = new ConcurrentHashMap<>();

    private MemoryStatue() {}

    static void register(@Nonnull JavaPlugin plugin) {
        Phasing.registerLevelProvider(KEY, player -> LEVELS.getOrDefault(player, 0));
        plugin.getEntityStoreRegistry().registerSystem(new Tracker());
        // The level is only known while the player is online in the temple; drop it when they leave the server.
        plugin.getEventRegistry()
                .registerGlobal(
                        PlayerDisconnectEvent.class,
                        event -> LEVELS.remove(event.getPlayerRef().getUuid()));
    }

    @Nonnull
    static List<PhaseCell> cells() {
        return List.of();
    }

    /** The carried-memories level of a player's memories component (see the class doc); not the shared pool level. */
    static int level(@Nullable PlayerMemories memories) {
        if (memories == null || memories.getMemoriesCapacity() <= 0) {
            return 0;
        }
        return 1 + memories.getRecordedMemories().size();
    }

    /** Records the player's level; true when it changed. */
    static boolean update(@Nonnull UUID player, int level) {
        Integer old = level == 0 ? LEVELS.remove(player) : LEVELS.put(player, level);
        return (old == null ? 0 : old) != level;
    }

    /** Polls the players of the temple world once per second while phasing is active there. */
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
