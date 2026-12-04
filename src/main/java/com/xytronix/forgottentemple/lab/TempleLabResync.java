package com.xytronix.forgottentemple.lab;

import com.hypixel.hytale.assetstore.AssetRegistry;
import com.hypixel.hytale.builtin.triggervolumes.TriggerVolumesPlugin;
import com.hypixel.hytale.builtin.triggervolumes.effect.SignalTag;
import com.hypixel.hytale.builtin.triggervolumes.effect.TriggerEventType;
import com.hypixel.hytale.builtin.triggervolumes.manager.TriggerVolumeManager;
import com.hypixel.hytale.builtin.triggervolumes.manager.VolumeEntry;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.WorldChunk;
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;
import com.xytronix.forgottentemple.phasing.CraftGate;
import com.xytronix.forgottentemple.phasing.Phasing;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import javax.annotation.Nonnull;

public final class TempleLabResync {
    static final String MARKER_FILE = ".forgotten-temple-lab-resync";
    static final int VERSION = 1;
    static final String POWER_KEY = "goblin_lab_power";
    static final String TELEPORTER_KEY = "goblin_lab_teleporter";
    static final String POWER_TAG = "RequiresPower=true";
    static final Map<String, String> RECIPE_KEYS =
            Map.of("goblin_lab_recipe_a", "A", "goblin_lab_recipe_b", "B", "goblin_lab_recipe_c", "C");
    static final List<String> STATION_KEYS =
            List.of(POWER_KEY, TELEPORTER_KEY, "goblin_lab_recipe_a", "goblin_lab_recipe_b", "goblin_lab_recipe_c");
    private static final int[][] LAB_SECTIONS = {{155, 5, 157}, {158, 5, 156}};
    private static final long SETTLE_SECONDS = 1;
    private static final long RELEASE_DELAY_SECONDS = 15;

    record Signal(String matchTag, String key, String value) {
        @Override
        public String toString() {
            return key + "=" + value + " -> " + matchTag;
        }
    }

    private TempleLabResync() {}

    public static void runOnce(@Nonnull World world, @Nonnull HytaleLogger logger) {
        Path marker = world.getSavePath().resolve(MARKER_FILE);
        if (readMarker(marker) >= VERSION) {
            logger.at(Level.INFO).log("Goblin Lab resync already done in %s (%s)", world.getName(), marker);
            return;
        }
        if (Phasing.isActive(world)) {
            // Under phasing the shared lab stays as it is (station levels are per player) and the world's lab levels
            // are raised for the bench tag check; resync the shared lab on the first start with phasing off.
            logger.at(Level.INFO).log("Goblin Lab resync in %s deferred: per-player phasing is on", world.getName());
            return;
        }
        try {
            ChunkStore chunkStore = world.getChunkStore();
            List<CompletableFuture<Ref<ChunkStore>>> loads = new ArrayList<>();
            for (int[] section : LAB_SECTIONS) {
                loads.add(chunkStore.getChunkSectionReferenceAsync(
                        section[0], section[1], section[2], GetChunkFlags.SET_TICKING | GetChunkFlags.NO_GENERATE));
            }
            CompletableFuture.allOf(loads.toArray(CompletableFuture[]::new)).whenComplete((ignored, failure) -> {
                if (failure != null) {
                    logger.at(Level.WARNING).withCause(failure).log(
                            "Goblin Lab resync in %s skipped: lab sections did not load", world.getName());
                    return;
                }
                world.execute(() -> holdAndResync(world, logger, marker, loads));
            });
        } catch (LinkageError failure) {
            logger.at(Level.WARNING).withCause(failure).log(
                    "Goblin Lab resync disabled: this server's chunk or trigger volume API is not supported");
        }
    }

    private static void holdAndResync(
            @Nonnull World world,
            @Nonnull HytaleLogger logger,
            @Nonnull Path marker,
            @Nonnull List<CompletableFuture<Ref<ChunkStore>>> loads) {
        List<Runnable> releases = new ArrayList<>();
        try {
            ChunkStore chunkStore = world.getChunkStore();
            for (CompletableFuture<Ref<ChunkStore>> load : loads) {
                hold(chunkStore, load.join(), releases);
            }
        } catch (RuntimeException | LinkageError failure) {
            logger.at(Level.WARNING).withCause(failure).log("Goblin Lab resync in %s failed", world.getName());
            releases.forEach(Runnable::run);
            return;
        }
        CompletableFuture.delayedExecutor(SETTLE_SECONDS, TimeUnit.SECONDS, world)
                .execute(() -> resync(world, logger, marker, releases));
    }

    private static void resync(
            @Nonnull World world,
            @Nonnull HytaleLogger logger,
            @Nonnull Path marker,
            @Nonnull List<Runnable> releases) {
        if (Phasing.isActive(world) || CraftGate.worldUnlockPending(world)) {
            // Lab levels FT raised for crafting are not confirmed restored yet: never resync from them (no marker).
            logger.at(Level.INFO).log(
                    "Goblin Lab resync in %s deferred: lab levels raised for per-player crafting are not restored yet",
                    world.getName());
            CompletableFuture.delayedExecutor(RELEASE_DELAY_SECONDS, TimeUnit.SECONDS, world)
                    .execute(() -> releases.forEach(Runnable::run));
            return;
        }
        try {
            Map<String, Integer> levels = new LinkedHashMap<>();
            for (String key : STATION_KEYS) {
                levels.put(key, TempleLabState.getLevel(null, world, null, key));
            }
            TriggerVolumeManager manager = world.getEntityStore()
                    .getStore()
                    .getResource(TriggerVolumesPlugin.get().getManagerResourceType());
            List<String> sent = new ArrayList<>();
            int powered = 0;
            for (Signal signal : signalsFor(levels)) {
                int count = send(manager, signal);
                if (POWER_TAG.equals(signal.matchTag())) {
                    powered += count;
                }
                sent.add(signal + " x" + count);
            }
            if (levels.getOrDefault(POWER_KEY, 0) >= 1 && powered == 0) {
                logger.at(Level.WARNING).log(
                        "Goblin Lab resync in %s found a powered generator but no lab volumes; it runs again on the next start",
                        world.getName());
                return;
            }
            logger.at(Level.INFO).log(
                    "Goblin Lab resync in %s: station levels %s, sections held %d, signals %s",
                    world.getName(), levels, releases.size(), sent);
            try {
                writeMarker(marker);
            } catch (IOException failure) {
                logger.at(Level.WARNING).withCause(failure).log(
                        "Goblin Lab resync in %s sent its signals but could not write %s; it runs again on the next start",
                        world.getName(), marker);
            }
        } catch (RuntimeException | LinkageError failure) {
            logger.at(Level.WARNING).withCause(failure).log("Goblin Lab resync in %s failed", world.getName());
        } finally {
            CompletableFuture.delayedExecutor(RELEASE_DELAY_SECONDS, TimeUnit.SECONDS, world)
                    .execute(() -> {
                        releases.forEach(Runnable::run);
                        logger.at(Level.INFO).log("Goblin Lab resync released lab sections in %s", world.getName());
                    });
        }
    }

    private static void hold(
            @Nonnull ChunkStore chunkStore, Ref<ChunkStore> sectionRef, @Nonnull List<Runnable> releases) {
        if (sectionRef == null || !sectionRef.isValid()) {
            throw new IllegalStateException("lab section not present");
        }
        ChunkSection section = chunkStore.getStore().getComponent(sectionRef, ChunkSection.getComponentType());
        if (section == null) {
            throw new IllegalStateException("lab section not loaded");
        }
        section.addKeepLoaded();
        releases.add(section::removeKeepLoaded);
        Ref<ChunkStore> columnRef = chunkStore.getChunkReference(ChunkUtil.indexChunk(section.getX(), section.getZ()));
        WorldChunk column = columnRef == null || !columnRef.isValid()
                ? null
                : chunkStore.getStore().getComponent(columnRef, WorldChunk.getComponentType());
        if (column != null) {
            column.addKeepLoaded();
            releases.add(column::removeKeepLoaded);
        }
    }

    private static int send(@Nonnull TriggerVolumeManager manager, @Nonnull Signal signal) {
        int tagIndex = AssetRegistry.getTagIndex(signal.matchTag());
        if (tagIndex == AssetRegistry.TAG_NOT_FOUND) {
            return 0;
        }
        List<SignalTag> tags = List.of(new SignalTag(signal.key(), signal.value()));
        List<VolumeEntry> volumes = manager.getVolumesByTag(tagIndex);
        for (VolumeEntry volume : volumes) {
            manager.enqueueVolumeEvent(
                    TriggerEventType.SIGNAL_RECEIVED,
                    null,
                    TriggerVolumeManager.ENVIRONMENT_ACTOR_UUID,
                    volume.getId(),
                    tags,
                    volume.getPosition(),
                    null);
        }
        return volumes.size();
    }

    static List<Signal> signalsFor(@Nonnull Map<String, Integer> levels) {
        List<Signal> signals = new ArrayList<>();
        if (levels.getOrDefault(POWER_KEY, 0) < 1) {
            return signals;
        }
        signals.add(new Signal(POWER_TAG, "GoblinLabPower", "On"));
        signals.add(new Signal(POWER_TAG, "GoblinLabSync", "On"));
        for (String key : List.of("goblin_lab_recipe_a", "goblin_lab_recipe_b", "goblin_lab_recipe_c")) {
            if (levels.getOrDefault(key, 0) >= 1) {
                String tag = "GoblinLabRecipe" + RECIPE_KEYS.get(key);
                signals.add(new Signal(tag + "=true", tag, "Sync"));
            }
        }
        if (levels.getOrDefault(TELEPORTER_KEY, 0) >= 1) {
            signals.add(new Signal("GoblinLabTeleporter=true", "GoblinLabTeleporter", "On"));
        }
        return signals;
    }

    static int readMarker(@Nonnull Path marker) {
        try {
            return Files.isRegularFile(marker)
                    ? Integer.parseInt(Files.readString(marker).strip())
                    : 0;
        } catch (IOException | NumberFormatException failure) {
            return 0;
        }
    }

    static void writeMarker(@Nonnull Path marker) throws IOException {
        Files.writeString(marker, VERSION + "\n");
    }
}
