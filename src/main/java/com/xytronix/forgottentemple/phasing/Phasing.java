package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.xytronix.forgottentemple.lab.TempleLabState;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.logging.Level;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public final class Phasing {
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static volatile BooleanSupplier enabled = () -> false;
    private static volatile Predicate<World> labWorld = world -> false;
    private static volatile PhaseStore store;
    private record LabMemo(@Nonnull java.lang.ref.WeakReference<World> world, boolean lab) {}

    private static volatile LabMemo labMemo;
    private static final Map<String, ToIntFunction<UUID>> PROVIDERS = new ConcurrentHashMap<>();

    private Phasing() {}

    public static void register(
            @Nonnull JavaPlugin plugin,
            @Nonnull BooleanSupplier enabledSupplier,
            @Nonnull Predicate<World> isLabWorld) {
        enabled = enabledSupplier;
        labWorld = isLabWorld;
        store = new PhaseStore(
                plugin.getDataDirectory().resolve("phasing.json"),
                message -> LOGGER.at(Level.WARNING).log("%s", message));
        plugin.getCodecRegistry(Interaction.CODEC)
                .register(PhasedUpgradeInteraction.ID, PhasedUpgradeInteraction.class, PhasedUpgradeInteraction.CODEC);
        register("view registration", () -> PhasingView.register(plugin));
        register("stations registration", () -> LabStations.register(plugin));
        register("crafting registration", () -> CraftGate.register(plugin));
        register("console registration", () -> ConsoleBreach.register(plugin));
        register("world events registration", () -> PhasedEvents.register(plugin));
        register("merchant stock registration", () -> MerchantStock.register(plugin));
        register("memory statue registration", () -> MemoryStatue.register(plugin));
        register("admin registration", () -> PhaseAdmin.register(plugin));
        LOGGER.at(Level.INFO).log(
                "Registered per-player lab phasing (%d players with progress)",
                store.playersWithProgress().size());
    }

    private static void register(@Nonnull String part, @Nonnull Runnable registration) {
        try {
            registration.run();
        } catch (RuntimeException | LinkageError failure) {
            LOGGER.at(Level.WARNING).withCause(failure).log("Phasing: %s failed", part);
        }
    }

    public static void shutdown() {
        PhaseStore current = store;
        if (current != null) {
            current.close();
        }
        register("view shutdown", PhasingView::shutdown);
        register("merchant stock shutdown", MerchantStock::shutdown);
        register("console shutdown", ConsoleBreach::shutdown);
    }

    public static boolean isEnabled() {
        return enabled.getAsBoolean();
    }

    public static boolean isActive(@Nullable World world) {
        if (world == null || !isEnabled() || !TempleLabState.isTempleWorld(world)) {
            return false;
        }
        LabMemo memo = labMemo;
        if (memo == null || memo.world().get() != world) {
            memo = new LabMemo(new java.lang.ref.WeakReference<>(world), labWorld.test(world));
            labMemo = memo;
        }
        return memo.lab();
    }

    @Nonnull
    public static com.hypixel.hytale.math.vector.Transform rejoinLanding(
            @Nonnull World templeWorld, @Nonnull UUID player, @Nonnull com.hypixel.hytale.math.vector.Transform landing) {
        var pos = landing.getPosition();
        if (!FenceGate.landInFront(isActive(templeWorld), pos.x, pos.y, pos.z, level(player, LabStations.POWER))) {
            return landing;
        }
        return new com.hypixel.hytale.math.vector.Transform(
                FenceGate.BACK_X, FenceGate.BACK_Y, FenceGate.BACK_Z, 0f, (float) Math.PI, 0f);
    }

    @Nonnull
    public static PhaseStore store() {
        PhaseStore current = store;
        if (current == null) {
            throw new IllegalStateException("phasing not registered");
        }
        return current;
    }

    public static int level(@Nullable UUID player, @Nonnull String key) {
        ToIntFunction<UUID> provider = PROVIDERS.get(key);
        if (provider != null) {
            return player == null ? 0 : provider.applyAsInt(player);
        }
        PhaseStore current = store;
        return current == null ? 0 : current.level(player, key);
    }

    public static void registerLevelProvider(@Nonnull String key, @Nonnull ToIntFunction<UUID> provider) {
        PROVIDERS.put(key, provider);
    }

    public static final Set<String> PHASED_KEYS = Set.of(
            "goblin_lab_power",
            "goblin_lab_teleporter",
            "goblin_lab_recipe_a",
            "goblin_lab_recipe_b",
            "goblin_lab_recipe_c",
            "goblin_lab_bench",
            "goblin_breach_duration");

    public static final String GATE = "goblin_lab_gate";

    public static boolean isPhasedKey(@Nullable String key) {
        return key != null && PHASED_KEYS.contains(key);
    }

    public static void onEnabledChanged() {
        PhaseStore current = store;
        if (current != null && isEnabled()) {
            for (PlayerRef player : Universe.get().getPlayers()) {
                current.seen(player.getUuid(), player.getUsername(), System.currentTimeMillis());
            }
        }
        PhasingView.refreshAll();
        CraftGate.onEnabledChanged();
    }
}
