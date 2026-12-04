package com.xytronix.forgottentemple.lab;

import com.hypixel.hytale.builtin.augmentblocks.AugmentBlock;
import com.hypixel.hytale.builtin.augmentblocks.AugmentBlocksSpatialSystem;
import com.hypixel.hytale.builtin.gameflags.GameFlagsResource;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.BlockPosition;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.xytronix.forgottentemple.phasing.Phasing;
import java.util.Map;
import java.util.TreeMap;
import java.util.logging.Level;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public final class TempleLabState {
    public static final String TEMPLE_WORLD_NAME = "ForgottenTemple";
    static final String LAB_FLAG_PREFIX = "goblin_lab_";
    static final String GENERATOR_FOUND_FLAG = "goblin_lab_generator_found";
    static final String BREACH_DURATION_FLAG = "goblin_breach_duration";
    static final String GATE_FLAG = "goblin_lab_gate";

    private TempleLabState() {}

    public static boolean isTempleWorld(@Nullable World world) {
        return world != null && TEMPLE_WORLD_NAME.equalsIgnoreCase(world.getName());
    }

    public static int getLevel(
            @Nullable Ref<EntityStore> actor,
            @Nonnull World world,
            @Nullable BlockPosition targetBlock,
            @Nonnull String key) {
        if (!isTempleWorld(world)) {
            return GameFlagsResource.get().getLevel(key);
        }
        if (Phasing.isPhasedKey(key) && Phasing.isActive(world)) {
            PlayerRef player = actor == null || !actor.isValid()
                    ? null
                    : actor.getStore().getComponent(actor, PlayerRef.getComponentType());
            return player == null ? 0 : Phasing.level(player.getUuid(), key);
        }
        if (targetBlock != null) {
            Ref<ChunkStore> blockRef = BlockModule.getBlockEntity(world, targetBlock.x, targetBlock.y, targetBlock.z);
            if (blockRef != null) {
                AugmentBlock block = blockRef.getStore().getComponent(blockRef, AugmentBlock.getComponentType());
                if (block != null && key.equals(block.getProgressionKey())) {
                    return levelOf(block);
                }
            }
        }
        int[] highest = {0};
        world.getChunkStore().getStore().forEachChunk(AugmentBlocksSpatialSystem.QUERY, (chunk, commandBuffer) -> {
            for (int i = 0, size = chunk.size(); i < size; i++) {
                AugmentBlock block = chunk.getComponent(i, AugmentBlock.getComponentType());
                if (block != null && key.equals(block.getProgressionKey())) {
                    highest[0] = Math.max(highest[0], levelOf(block));
                }
            }
        });
        return highest[0];
    }

    public static int levelOf(@Nonnull AugmentBlock block) {
        return block.getProgressionLevelOffset() + block.getCurrentLevel();
    }

    public static void warnIgnoredUniverseFlags(@Nonnull HytaleLogger logger) {
        Map<String, Integer> ignored = new TreeMap<>();
        for (Map.Entry<String, Integer> flag :
                GameFlagsResource.get().snapshot().entrySet()) {
            if (flag.getValue() != 0 && isIgnoredFlag(flag.getKey())) {
                ignored.put(flag.getKey(), flag.getValue());
            }
        }
        if (!ignored.isEmpty()) {
            logger.at(Level.WARNING).log(
                    "Universe game flags %s are set. The %s world does not read them, its Goblin Lab state is kept "
                            + "in the world itself. They only affect vanilla temple instances.",
                    ignored, TEMPLE_WORLD_NAME);
        }
    }

    static boolean isIgnoredFlag(@Nonnull String key) {
        return key.startsWith(LAB_FLAG_PREFIX) && !GENERATOR_FOUND_FLAG.equals(key) && !GATE_FLAG.equals(key);
    }
}
