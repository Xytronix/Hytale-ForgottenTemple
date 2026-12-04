package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.builtin.augmentblocks.AugmentBlock;
import com.hypixel.hytale.builtin.augmentblocks.AugmentBlocksUtils;
import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.DelayedSystem;
import com.hypixel.hytale.component.system.RefSystem;
import com.hypixel.hytale.component.system.tick.RunWhenPausedSystem;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.xytronix.forgottentemple.lab.TempleLabState;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import org.joml.Vector3i;

/**
 * Keeps the temple world's generator and recipe-set augment blocks granting their tags while phasing is active, so
 * vanilla's bench tag check ({@code CraftingManager.benchHasRequiredAugmentTags} -> {@code BenchBlock}
 * refresher -> {@code AugmentBlocksUtils.collectActiveAugmentTags}, which derives tags from each block's CURRENT LEVEL
 * via {@code AugmentBlock.collectGrantedAugmentTags}, release/pre identical :145-156) passes and {@link CraftGate}
 * decides per player.
 *
 * <p>Only {@code AugmentBlock.setCurrentLevel} is changed (plus the block marked for saving): no block state, no
 * volumes, no flags, so the world looks as before. Every changed block and its previous level is recorded in
 * {@code .forgotten-temple-craft-unlock} in the world folder; when phasing is not active the recorded levels are put
 * back (on chunk load, before anything reads them, and for loaded blocks within a second of the setting going off), and
 * the record is deleted once empty. With phasing never turned on nothing here touches the world.
 *
 * <p>Crash safety: an entry is written before a level is raised, and on restore it is KEPT until a later chunk load
 * reads the previous level back from disk (the lowered level was saved); a load that still finds the raised level
 * (crash before the save) lowers it again. While the record is non-empty the 1.1.1 lab resync waits
 * ({@link #pending}). A record line FT cannot parse is kept as it is and also keeps the resync waiting.
 */
final class CraftWorldUnlock {
    static final String RECORD_FILE = ".forgotten-temple-craft-unlock";
    private static final String RAW = "#raw:";
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final Map<Path, Map<String, Integer>> RECORDS = new ConcurrentHashMap<>();
    private static volatile boolean disabled;
    /** "world x y z key" restored in this server run (in memory: a restart re-checks on chunk load). */
    private static final java.util.Set<String> RESTORED = ConcurrentHashMap.newKeySet();

    private CraftWorldUnlock() {}

    static void register(@Nonnull JavaPlugin plugin) {
        plugin.getChunkStoreRegistry().registerSystem(new LoadSystem());
        plugin.getChunkStoreRegistry().registerSystem(new SyncSystem());
    }

    /**
     * Applies or restores one block; world thread. {@code loaded}: the block was just read from disk (chunk load).
     * Returns whether the block's level changed.
     */
    static boolean apply(
            @Nonnull World world,
            @Nonnull Ref<ChunkStore> ref,
            @Nonnull AugmentBlock block,
            boolean save,
            boolean loaded) {
        String key = block.getProgressionKey();
        if (key == null || !Phasing.isPhasedKey(key)) {
            return false;
        }
        Vector3i pos = new Vector3i();
        BlockModule.BlockStateInfo info =
                ref.getStore().getComponent(ref, BlockModule.BlockStateInfo.getComponentType());
        if (info == null || !info.fillWorldPos(ref.getStore(), pos)) {
            return false;
        }
        String at = pos.x + " " + pos.y + " " + pos.z + " " + key;
        Map<String, Integer> record = record(world);
        if (Phasing.isActive(world)) {
            int target = CraftRules.unlockLevel(key, block.getCurrentLevel(), block.getMaxLevel());
            if (target < 0) {
                return false;
            }
            boolean added = record.putIfAbsent(at, block.getCurrentLevel()) == null;
            if (!write(world, record)) {
                if (added) {
                    record.remove(at);
                }
                return false;
            }
            block.setCurrentLevel(target);
            RESTORED.remove(world.getName() + " " + at);
        } else {
            Integer recorded = record.get(at);
            if (recorded == null) {
                return false;
            }
            int previous = Math.max(0, Math.min(recorded, block.getMaxLevel()));
            String restoredKey = world.getName() + " " + at;
            if (block.getCurrentLevel() == previous) {
                if (loaded) {
                    // Read back from disk at the previous level: the restore is persisted, the entry can go.
                    record.remove(at);
                    write(world, record);
                    RESTORED.remove(restoredKey);
                } else {
                    RESTORED.add(restoredKey);
                }
                return false;
            }
            // Above the recorded level: FT's raise never changes the block's state, a vanilla upgrade does
            // (AugmentUpgrades.tryUpgrade -> applyState(next.getState()), release/pre identical :88-91). A block that
            // shows the state of its current level is a shared 1.1.1 upgrade made after the restore: keep it and
            // drop the entry (review 2 N2).
            if (block.getCurrentLevel() > previous
                    && upgradedSince(
                            blockState(ref.getStore(), ref),
                            stateAt(block, previous),
                            stateAt(block, block.getCurrentLevel()))) {
                record.remove(at);
                write(world, record);
                RESTORED.remove(restoredKey);
                LOGGER.at(Level.INFO).log(
                        "Phasing: kept %s level %d at %s (upgraded in the shared lab since FT restored it)",
                        key, block.getCurrentLevel(), at);
                return false;
            }
            // Restored once in this run: only a chunk LOAD that still shows the raised level (a crash before the
            // restore was saved) lowers it again; the 1 s pass leaves it alone.
            if (RESTORED.contains(restoredKey) && !(loaded && block.getCurrentLevel() > previous)) {
                return false;
            }
            block.setCurrentLevel(previous);
            RESTORED.add(restoredKey);
        }
        if (save) {
            info.markNeedsSaving(ref.getStore());
        }
        return true;
    }

    /**
     * Whether a block above its recorded level got there through a vanilla upgrade: it shows the state of its current
     * level, and that state differs from the state of the recorded level (FT's raise leaves the state as it was). The
     * base state is {@code null} (or {@code "default"}).
     */
    static boolean upgradedSince(
            @Nullable String blockState, @Nullable String stateAtPrevious, @Nullable String stateAtCurrent) {
        String shown = base(blockState);
        String current = base(stateAtCurrent);
        return current != null && current.equals(shown) && !current.equals(base(stateAtPrevious));
    }

    @Nullable
    private static String base(@Nullable String state) {
        return state == null || "default".equals(state) ? null : state;
    }

    /** The state a vanilla upgrade path leaves on the block at {@code level}: the last level up to it with a state. */
    @Nullable
    private static String stateAt(@Nonnull AugmentBlock block, int level) {
        for (int l = Math.min(level, block.getMaxLevel()); l >= 1; l--) {
            var upgrade = block.getLevel(l);
            if (upgrade != null && upgrade.getState() != null) {
                return upgrade.getState();
            }
        }
        return null;
    }

    /** The interaction state of the block placed at {@code ref}, {@code null} for its base block. */
    @Nullable
    private static String blockState(@Nonnull Store<ChunkStore> store, @Nonnull Ref<ChunkStore> ref) {
        BlockType type = AugmentBlocksUtils.currentBlockType(store, ref);
        return type == null ? null : type.getStateForBlock(type);
    }

    /**
     * Whether the world may still hold raised lab levels FT has not confirmed as restored (record non-empty): the
     * 1.1.1 lab resync must not read world levels then. Any thread.
     */
    static boolean pending(@Nonnull World world) {
        return !record(world).isEmpty();
    }

    private static void sync(@Nonnull World world, @Nonnull Store<ChunkStore> store) {
        boolean active = Phasing.isActive(world);
        if (!active && record(world).isEmpty()) {
            return;
        }
        List<Ref<ChunkStore>> refs = new ArrayList<>();
        store.forEachChunk(AugmentBlock.getComponentType(), (chunk, commandBuffer) -> {
            for (int i = 0, size = chunk.size(); i < size; i++) {
                refs.add(chunk.getReferenceTo(i));
            }
        });
        int changed = 0;
        for (Ref<ChunkStore> ref : refs) {
            AugmentBlock block = ref.isValid() ? store.getComponent(ref, AugmentBlock.getComponentType()) : null;
            if (block != null && apply(world, ref, block, true, false)) {
                changed++;
            }
        }
        if (changed > 0) {
            LOGGER.at(Level.INFO).log(
                    "Phasing: world unlock %s %d lab blocks in %s",
                    active ? "raised" : "restored", changed, world.getName());
        }
    }

    /** Immediate pass for a world (setting toggled): world thread via {@code execute}. */
    static void syncNow(@Nonnull World world) {
        if (disabled || !TempleLabState.isTempleWorld(world)) {
            return;
        }
        world.execute(() -> guard(() -> sync(world, world.getChunkStore().getStore())));
    }

    @Nonnull
    private static Map<String, Integer> record(@Nonnull World world) {
        return RECORDS.computeIfAbsent(world.getSavePath().resolve(RECORD_FILE), CraftWorldUnlock::read);
    }

    @Nonnull
    static Map<String, Integer> read(@Nonnull Path file) {
        Map<String, Integer> out = new ConcurrentHashMap<>();
        if (!Files.isRegularFile(file)) {
            return out;
        }
        try {
            for (String line : Files.readAllLines(file)) {
                Map.Entry<String, Integer> entry = parse(line);
                if (entry != null) {
                    out.put(entry.getKey(), entry.getValue());
                } else if (!line.isBlank()) {
                    out.put(RAW + line, -1);
                    LOGGER.at(Level.WARNING).log("Phasing: kept unreadable line '%s' of %s as it is", line, file);
                }
            }
        } catch (IOException failure) {
            LOGGER.at(Level.WARNING).withCause(failure).log("Phasing: cannot read %s", file);
            out.put(RAW + "# unreadable record file, kept", -1);
        }
        if (!out.isEmpty()) {
            LOGGER.at(Level.INFO).log(
                    "Phasing: %s lists %d lab blocks whose world level FT raised for crafting; they are lowered again"
                            + " when their chunk loads with phasing off (the 1.1.1 lab resync waits until then)",
                    file, out.size());
        }
        return out;
    }

    /** {@code "x y z key previousLevel"} -> ({@code "x y z key"}, previousLevel). */
    @Nullable
    static Map.Entry<String, Integer> parse(@Nonnull String line) {
        String[] parts = line.strip().split(" ");
        if (parts.length != 5) {
            return null;
        }
        try {
            Integer.parseInt(parts[0]);
            Integer.parseInt(parts[1]);
            Integer.parseInt(parts[2]);
            return Map.entry(parts[0] + " " + parts[1] + " " + parts[2] + " " + parts[3], Integer.parseInt(parts[4]));
        } catch (NumberFormatException bad) {
            return null;
        }
    }

    /** Writes the record (atomic move); false when it could not be written. */
    private static boolean write(@Nonnull World world, @Nonnull Map<String, Integer> record) {
        Path file = world.getSavePath().resolve(RECORD_FILE);
        try {
            if (record.isEmpty()) {
                Files.deleteIfExists(file);
                return true;
            }
            List<String> lines = new ArrayList<>();
            record.forEach(
                    (at, previous) -> lines.add(at.startsWith(RAW) ? at.substring(RAW.length()) : at + " " + previous));
            lines.sort(null);
            Path tmp = file.resolveSibling(RECORD_FILE + ".tmp");
            Files.write(tmp, lines);
            Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException failure) {
            LOGGER.at(Level.WARNING).withCause(failure).log(
                    "Phasing: cannot write %s; world levels left as they are", file);
            return false;
        }
    }

    private static void guard(@Nonnull Runnable work) {
        if (disabled) {
            return;
        }
        try {
            work.run();
        } catch (LinkageError failure) {
            disabled = true;
            LOGGER.at(Level.WARNING).withCause(failure).log(
                    "Phasing world unlock disabled: this server's augment block API is not supported. Lab blocks listed"
                            + " in %s files stay at their raised level until FT runs on a supported server.",
                    RECORD_FILE);
        }
    }

    /** Lab augment blocks entering the store: unlock (phasing active) or restore a recorded level (not active). */
    static final class LoadSystem extends RefSystem<ChunkStore> {
        @Override
        public Query<ChunkStore> getQuery() {
            return Query.and(AugmentBlock.getComponentType(), BlockModule.BlockStateInfo.getComponentType());
        }

        @Override
        public void onEntityAdded(
                @Nonnull Ref<ChunkStore> ref,
                @Nonnull AddReason reason,
                @Nonnull Store<ChunkStore> store,
                @Nonnull CommandBuffer<ChunkStore> commandBuffer) {
            World world = store.getExternalData().getWorld();
            if (disabled || !TempleLabState.isTempleWorld(world)) {
                return;
            }
            // Deferred like vanilla's AugmentProgressionRestoreSystem: the component is complete after the add.
            world.execute(() -> guard(() -> {
                if (!ref.isValid()) {
                    return;
                }
                AugmentBlock block = store.getComponent(ref, AugmentBlock.getComponentType());
                if (block != null && apply(world, ref, block, true, reason == AddReason.LOAD)) {
                    LOGGER.at(Level.INFO).log(
                            "Phasing: world unlock %s %s level %d",
                            Phasing.isActive(world) ? "raised" : "restored",
                            block.getProgressionKey(),
                            block.getCurrentLevel());
                }
            }));
        }

        @Override
        public void onEntityRemove(
                @Nonnull Ref<ChunkStore> ref,
                @Nonnull RemoveReason reason,
                @Nonnull Store<ChunkStore> store,
                @Nonnull CommandBuffer<ChunkStore> commandBuffer) {}
    }

    /**
     * Once a second in the temple world: follows the setting for loaded blocks (on: unlock, off: restore). Runs when
     * paused too: the temple's chunk store only gets {@code pausedTick} (World.tick rel :448-452, block ticking off).
     */
    static final class SyncSystem extends DelayedSystem<ChunkStore> implements RunWhenPausedSystem<ChunkStore> {
        SyncSystem() {
            super(1.0f);
        }

        @Override
        public void delayedTick(float dt, int systemIndex, @Nonnull Store<ChunkStore> store) {
            World world = store.getExternalData().getWorld();
            if (disabled || !TempleLabState.isTempleWorld(world)) {
                return;
            }
            guard(() -> sync(world, store));
        }
    }
}
