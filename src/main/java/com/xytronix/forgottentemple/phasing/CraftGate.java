package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.builtin.augmentblocks.AugmentBlock;
import com.hypixel.hytale.builtin.crafting.component.CraftingManager;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.BenchRequirement;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.bench.Bench;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.windows.BlockWindow;
import com.hypixel.hytale.server.core.entity.entities.player.windows.Window;
import com.hypixel.hytale.server.core.event.events.ecs.CraftRecipeEvent;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.xytronix.forgottentemple.lab.TempleLabState;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Per-player recipe sets A/B/C and bench tier (crafting gate).
 *
 * <p>The recipe-set blocks run {@link PhasedUpgradeInteraction} in front of their vanilla Use chain (assets), so a
 * player repairs a set for themselves only. Vanilla validates a craft against the tags the WORLD grants around the
 * bench ({@code CraftingManager.benchHasRequiredAugmentTags}, release :1169-1191, pre :1248-1258), so while phasing is
 * active {@link CraftWorldUnlock} keeps the world's generator and recipe sets granting their tags (levels only, no
 * block state, no volumes) and this gate cancels {@link CraftRecipeEvent.Pre} (fired by both {@code craftItem} and
 * {@code queueCraft}, release :235-239 / :329-333, pre :242-246 / :336-340) for a player whose OWN levels lack a
 * phased tag the recipe needs, or whose own bench tier is below the recipe's tier.
 *
 * <p>Bench tier: the Goblin bench ({@code GoblinLab_Tinkering_Bench}, ProgressionKey {@code goblin_lab_bench}, offset 1,
 * no augment levels) declares ONE tier ({@code Bench.TierLevels: [{}]}) on 0.7.7 and pre.7 and no Goblin recipe sets a
 * {@code RequiredTierLevel}, so there is no tier upgrade and no per-player tier work. The gate still reads a player's
 * tier from their {@code goblin_lab_bench} entry (vanilla encoding, {@link CraftRules#playerTier}) for a future bench
 * with more tiers; the bench window always shows the shared tier.
 */
public final class CraftGate {
    static final String BENCH_KEY = "goblin_lab_bench";
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static volatile boolean disabled;

    private CraftGate() {}

    static void register(@Nonnull JavaPlugin plugin) {
        plugin.getCodecRegistry(Interaction.CODEC)
                .register(CraftPhasedInteraction.ID, CraftPhasedInteraction.class, CraftPhasedInteraction.CODEC);
        plugin.getEntityStoreRegistry().registerSystem(new PreGate());
        CraftWorldUnlock.register(plugin);
        Phasing.store().addListener(CraftGate::cancelQueueAfterReset);
    }

    /**
     * Whether the temple world may still hold lab levels FT raised for crafting and has not confirmed as restored; the
     * 1.1.1 lab resync must not read world levels then.
     */
    public static boolean worldUnlockPending(@Nonnull World world) {
        return CraftWorldUnlock.pending(world);
    }

    /** The setting changed: unlock or restore the loaded lab blocks now instead of on the next 1 s pass. */
    public static void onEnabledChanged() {
        World world = Universe.get().getWorld(TempleLabState.TEMPLE_WORLD_NAME);
        if (world != null) {
            CraftWorldUnlock.syncNow(world);
        }
    }

    /**
     * A reset player's queued crafts were accepted against progress they no longer have: cancel them (vanilla
     * {@code cancelAllCrafting} refunds the current job's inputs) instead of letting them finish.
     */
    private static void cancelQueueAfterReset(@Nonnull UUID uuid) {
        if (disabled || Phasing.store().hasAny(uuid)) {
            return;
        }
        PlayerRef player = Universe.get().getPlayer(uuid);
        Ref<EntityStore> ref = player == null ? null : player.getReference();
        if (ref == null || !ref.isValid()) {
            return;
        }
        World world = ref.getStore().getExternalData().getWorld();
        if (!Phasing.isActive(world)) {
            return;
        }
        world.execute(() -> {
            try {
                if (!ref.isValid()) {
                    return;
                }
                CraftingManager crafting = ref.getStore().getComponent(ref, CraftingManager.getComponentType());
                if (crafting != null
                        && crafting.getRemainingQueueSize() > 0
                        && crafting.cancelAllCrafting(ref, ref.getStore())) {
                    player.sendMessage(Message.raw("Your queued crafts were cancelled: your lab progress was reset."));
                    LOGGER.at(Level.INFO).log(
                            "Phasing: cancelled queued crafts of %s after a reset", player.getUsername());
                }
            } catch (LinkageError failure) {
                disabled = true;
                LOGGER.at(Level.WARNING).withCause(failure).log(
                        "Phasing crafting gate disabled: this server's crafting API is not supported");
            }
        });
    }

    /**
     * Recipe-set blocks (On per player) with their filler cells (Chapter1 survey, probe CR6 on 0.7.7: A at 4966,162,5042
     * fills 5043 and y 163; B 5038 and C 5040 fill y 163; filler/rotation kept from the world) and the glowing pipe each
     * set's volume lights.
     */
    @Nonnull
    static List<PhaseCell> cells() {
        List<PhaseCell> out = new ArrayList<>();
        set(out, "A", 5042, 5043);
        set(out, "B", 5038, 5038);
        set(out, "C", 5040, 5040);
        return out;
    }

    private static void set(List<PhaseCell> out, String letter, int z, int zEnd) {
        String key = "goblin_lab_recipe_" + letter.toLowerCase(java.util.Locale.ROOT);
        String block = "GoblinLab_Tinkering_Bench_Recipeset_" + letter;
        for (int cz = z; cz <= zEnd; cz++) {
            for (int y = 162; y <= 163; y++) {
                out.add(new PhaseCell(
                        4966, y, cz, key, 1, PhaseCell.Look.of(block, null), PhaseCell.Look.of(block, "On")));
            }
        }
        // TriggerVolumeData GoblinLabRecipe<X> volume "pipe2": PlaceBlock Metal_Goblin_Iron_Pipe_Glowy at 4966,164,z.
        out.add(new PhaseCell(
                4966,
                164,
                z,
                key,
                1,
                PhaseCell.Look.of("Metal_Goblin_Iron_Pipe_Glowy", "Off"),
                PhaseCell.Look.of("Metal_Goblin_Iron_Pipe_Glowy", null)));
    }

    /** Cancels crafts the acting player has not unlocked for themselves (temple world, phasing active only). */
    static final class PreGate extends EntityEventSystem<EntityStore, CraftRecipeEvent.Pre> {
        PreGate() {
            super(CraftRecipeEvent.Pre.class);
        }

        @Override
        public Query<EntityStore> getQuery() {
            return PlayerRef.getComponentType();
        }

        @Override
        public void handle(
                int index,
                @Nonnull ArchetypeChunk<EntityStore> chunk,
                @Nonnull Store<EntityStore> store,
                @Nonnull CommandBuffer<EntityStore> commandBuffer,
                @Nonnull CraftRecipeEvent.Pre event) {
            if (disabled || event.isCancelled()) {
                return;
            }
            try {
                World world = store.getExternalData().getWorld();
                if (!Phasing.isActive(world)) {
                    return;
                }
                PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
                Player playerComponent = chunk.getComponent(index, Player.getComponentType());
                if (player == null || playerComponent == null) {
                    return;
                }
                String refusal = refusal(world, player.getUuid(), playerComponent, event);
                if (refusal != null) {
                    event.setCancelled(true);
                    player.sendMessage(Message.raw(refusal));
                    LOGGER.at(Level.INFO).log(
                            "Phasing: refused craft %s for %s: %s",
                            event.getCraftedRecipe().getId(), player.getUsername(), refusal);
                }
            } catch (LinkageError failure) {
                disabled = true;
                LOGGER.at(Level.WARNING).withCause(failure).log(
                        "Phasing crafting gate disabled: this server's crafting API is not supported");
            }
        }
    }

    /** Why the player may not craft this at their open bench, or null when FT does not object. */
    @Nullable
    private static String refusal(
            @Nonnull World world, @Nonnull UUID uuid, @Nonnull Player player, @Nonnull CraftRecipeEvent.Pre event) {
        BenchRequirement[] requirements = event.getCraftedRecipe().getBenchRequirement();
        if (requirements == null || requirements.length == 0) {
            return null;
        }
        BlockWindow window = openBench(player);
        if (window == null) {
            return null;
        }
        Bench bench = window.getBlockType().getBench();
        int playerTier = playerTier(world, window, uuid);
        String first = null;
        for (BenchRequirement requirement : requirements) {
            if (requirement == null
                    || requirement.type != bench.getType()
                    || !bench.getId().equals(requirement.id)) {
                continue;
            }
            CraftRules.Verdict verdict = CraftRules.check(
                    requirement.requiredAugmentTags,
                    requirement.requiredTierLevel,
                    playerTier,
                    key -> Phasing.level(uuid, key));
            if (verdict == CraftRules.Verdict.ALLOW) {
                return null;
            }
            if (first == null) {
                first = CraftRules.message(
                        verdict,
                        CraftRules.missingSet(requirement.requiredAugmentTags, key -> Phasing.level(uuid, key)),
                        requirement.requiredTierLevel);
            }
        }
        return first;
    }

    @Nullable
    private static BlockWindow openBench(@Nonnull Player player) {
        for (Window window : player.getWindowManager().getWindows()) {
            if (window instanceof BlockWindow blockWindow
                    && blockWindow.getBlockType() != null
                    && blockWindow.getBlockType().getBench() != null) {
                return blockWindow;
            }
        }
        return null;
    }

    /**
     * The player's own tier at this bench when the bench's progression key is phased, else no FT limit (vanilla checks
     * the bench's own tier).
     */
    private static int playerTier(@Nonnull World world, @Nonnull BlockWindow window, @Nonnull UUID uuid) {
        Ref<ChunkStore> ref = BlockModule.getBlockEntity(world, window.getX(), window.getY(), window.getZ());
        AugmentBlock block = ref == null || !ref.isValid()
                ? null
                : ref.getStore().getComponent(ref, AugmentBlock.getComponentType());
        if (block == null || !BENCH_KEY.equals(block.getProgressionKey())) {
            return Integer.MAX_VALUE;
        }
        return CraftRules.playerTier(
                Phasing.level(uuid, BENCH_KEY), block.getProgressionLevelOffset(), block.getMaxLevel());
    }
}
