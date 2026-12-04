package com.xytronix.forgottentemple.worldgen;

import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.environment.config.Environment;
import com.hypixel.hytale.server.core.universe.world.worldgen.GeneratedBlockChunk;
import com.hypixel.hytale.server.core.universe.world.worldgen.GeneratedChunk;
import com.hypixel.hytale.server.core.universe.world.worldgen.IWorldGen;
import com.hypixel.hytale.server.core.universe.world.worldgen.WorldGenTimingsCollector;
import com.hypixel.hytale.server.core.work.WorkItem;
import it.unimi.dsi.fastutil.longs.Long2FloatFunction;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongPredicate;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * One class for both server lines. Compiled against 0.8.0-pre.7, where {@code IWorldGen.generate} is the 4-arg
 * {@link WorkItem} method; the 6-arg {@link CompletableFuture} method is the 0.7.7 {@code IWorldGen.generate}. The
 * JVM links an interface call by name and descriptor, so on each line the server calls the method its own
 * {@code IWorldGen} declares and never touches the other one. {@link WorkItem} is only named in the 4-arg method
 * and is resolved lazily, so 0.7.7 (which has no {@code WorkItem}) never loads it.
 */
public class ForgottenTempleWorldGen implements IWorldGen {

    private static final int SPAWN_X = 5095;
    private static final int SPAWN_Y = 169;
    private static final int SPAWN_Z = 4983;

    private static final String SPAWN_BLOCK_KEY = "Rock_Bedrock";

    private static final String ENVIRONMENT_KEY = "Env_Forgotten_Temple_Exterior";

    private static final int TEMPLE_TINT_COLOR = 0xFF5b9e28;

    private static volatile int environmentId = -1;
    private static volatile int spawnBlockId = -1;

    public ForgottenTempleWorldGen() {}

    /** 0.8.0-pre.7 {@code IWorldGen.generate}: the chunk is cheap, so the item is already completed. */
    @Override
    @Nonnull
    public WorkItem<GeneratedChunk> generate(int seed, long index, int chunkX, int chunkZ) {
        return WorkItem.completed(generateChunk(null, index, chunkX, chunkZ));
    }

    /** 0.7.7 {@code IWorldGen.generate} (not an override when compiled against pre.7). */
    @Nonnull
    public CompletableFuture<GeneratedChunk> generate(
            int seed,
            long index,
            int chunkX,
            int chunkZ,
            @Nullable LongPredicate stillNeeded,
            @Nullable Long2FloatFunction priority) {
        return CompletableFuture.supplyAsync(() -> generateChunk(stillNeeded, index, chunkX, chunkZ));
    }

    private GeneratedChunk generateChunk(LongPredicate stillNeeded, long index, int chunkX, int chunkZ) {
        if (stillNeeded != null && !stillNeeded.test(index)) {
            return null;
        }

        GeneratedChunk chunk = new GeneratedChunk();
        GeneratedBlockChunk blockChunk = chunk.getBlockChunk();
        blockChunk.setCoordinates(index, chunkX, chunkZ);

        ensureIdsResolved();

        for (int localX = 0; localX < ChunkUtil.SIZE; localX++) {
            for (int localZ = 0; localZ < ChunkUtil.SIZE; localZ++) {
                blockChunk.setTint(localX, localZ, TEMPLE_TINT_COLOR);
                blockChunk.setEnvironmentColumn(localX, localZ, environmentId);
            }
        }

        int chunkMinX = chunkX * ChunkUtil.SIZE;
        int chunkMinZ = chunkZ * ChunkUtil.SIZE;

        if (SPAWN_X >= chunkMinX
                && SPAWN_X < chunkMinX + ChunkUtil.SIZE
                && SPAWN_Z >= chunkMinZ
                && SPAWN_Z < chunkMinZ + ChunkUtil.SIZE) {

            int localSpawnX = SPAWN_X - chunkMinX;
            int localSpawnZ = SPAWN_Z - chunkMinZ;

            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int lx = localSpawnX + dx;
                    int lz = localSpawnZ + dz;
                    if (lx >= 0 && lx < ChunkUtil.SIZE && lz >= 0 && lz < ChunkUtil.SIZE) {
                        blockChunk.setBlock(lx, SPAWN_Y - 1, lz, spawnBlockId, 0, 0);
                    }
                }
            }
        }

        return chunk;
    }

    private void ensureIdsResolved() {
        if (environmentId < 0) {
            synchronized (ForgottenTempleWorldGen.class) {
                if (environmentId < 0) {
                    int environment = Environment.getAssetMap().getIndex(ENVIRONMENT_KEY);
                    if (environment < 0) {
                        environment = Environment.getAssetMap().getIndex("Env_Default_Void");
                    }

                    spawnBlockId = BlockType.getBlockIdOrUnknown(
                            SPAWN_BLOCK_KEY, "Failed to find block key {0}, using fallback for spawn platform");
                    environmentId = environment;
                }
            }
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    @Nonnull
    public Transform[] getSpawnPoints(int count) {
        return new Transform[] {new Transform(SPAWN_X, SPAWN_Y, SPAWN_Z + 0.5, 0, (float) (Math.PI / 2), 0)};
    }

    @Override
    @Nullable
    public WorldGenTimingsCollector getTimings() {
        return null;
    }
}
