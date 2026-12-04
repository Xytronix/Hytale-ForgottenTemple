package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.builtin.instances.config.InstanceWorldConfig;
import com.hypixel.hytale.builtin.instances.config.WorldReturnPoint;
import com.hypixel.hytale.builtin.portals.integrations.PortalUpgradesConfig;
import com.hypixel.hytale.builtin.portals.integrations.PortalWorldConfig;
import com.hypixel.hytale.builtin.portals.resources.PortalWorld;
import com.hypixel.hytale.builtin.portals.ui.PortalSummonPrompt;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.event.EventPriority;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.packets.interface_.PortalSummonPageResult;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.gameplay.GameplayConfig;
import com.hypixel.hytale.server.core.asset.type.item.config.PortalKey;
import com.hypixel.hytale.server.core.asset.type.portalworld.PortalType;
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.io.adapter.PacketAdapters;
import com.hypixel.hytale.server.core.io.adapter.PacketFilter;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.events.RemoveWorldEvent;
import com.hypixel.hytale.server.core.universe.world.events.StartWorldEvent;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.xytronix.forgottentemple.lab.TempleLabState;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Per-player lab console and per-player breach time while phasing is active.
 *
 * <p>Console: the asset puts {@link PhasedUpgradeInteraction} in front of the vanilla chain, so a Use upgrades
 * {@code goblin_breach_duration} for the acting player only (cost and power from the block's AugmentBlock config);
 * the world console and the universe flag stay as they are ({@code TempleLabConsoleSystem} stops raising the flag
 * while phasing is active). The player sees their own console state through {@link #cells()}.
 *
 * <p>Breach time, without a Mixin: vanilla configures every portal world once with
 * {@code TimeLimitSeconds + extra(universe flag)} ({@code PortalWorldUtils.configurePortalWorld}, identical 0.7.7 and
 * pre.7). When the first player is added to a portal world whose type upgrades on {@code goblin_breach_duration}, FT
 * adds the opener's bonus ({@code PortalUpgrades} of the type's gameplay config for the opener's console level) minus
 * the extra the universe flag already gave, through the public {@link PortalWorld#setRemainingSeconds}. Opener: a
 * gateway breach (portal device summon) = the player who confirmed the summon page; a world-event portal or any other
 * instance spawn = the first player added to the world. Everybody in a breach shares its one timer.
 */
public final class ConsoleBreach {
    static final String KEY = "goblin_breach_duration";
    static final String BREACH_PORTAL_TYPE = "Goblin_Breach";
    /** Chapter1 lab console (FT temple layout). */
    static final int CONSOLE_X = 4982;

    static final int CONSOLE_Y = 162;
    static final int CONSOLE_Z = 5047;
    private static final String CONSOLE = "GoblinLab_Console";

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final BreachTime.Summons SUMMONS = new BreachTime.Summons();
    /** Portal world UUID -> the player who summoned it (gateway path), until its first player is added. */
    private static final Map<UUID, UUID> SUMMONERS = new ConcurrentHashMap<>();
    /** Portal worlds FT already handled (bonus added or decided none); a marker file keeps it across restarts. */
    private static final Set<UUID> HANDLED = ConcurrentHashMap.newKeySet();
    /** Marker file in a portal world's folder: the opener bonus was applied there (F15). */
    static final String MARKER = "forgottentemple-breach-bonus.txt";

    private static volatile PacketFilter summonWatcher;

    private ConsoleBreach() {}

    static void register(@Nonnull JavaPlugin plugin) {
        PhasedUpgradeInteraction.addListener((actor, player, world, key, level) -> {
            if (KEY.equals(key)) {
                player.sendMessage(Message.raw(openingTimeText(level)));
            }
        });
        try {
            // PortalPagePacketHandler routes PortalSummonPageResult to PortalSummonPrompt.confirm ->
            // PortalDeviceSummonPage.summon (0.7.7 and pre.7 identical); the watcher sees the packet first.
            summonWatcher =
                    PacketAdapters.registerInbound((PlayerRef player, com.hypixel.hytale.protocol.Packet packet) -> {
                        if (packet instanceof PortalSummonPageResult result && result.summon) {
                            onSummonConfirmed(player);
                        }
                    });
            plugin.getEventRegistry()
                    .registerGlobal(EventPriority.LAST, StartWorldEvent.class, e -> onWorldStart(e.getWorld()));
            plugin.getEventRegistry()
                    .registerGlobal(EventPriority.LAST, PlayerReadyEvent.class, ConsoleBreach::onReady);
            plugin.getEventRegistry()
                    .registerGlobal(
                            PlayerDisconnectEvent.class,
                            e -> SUMMONS.forget(e.getPlayerRef().getUuid()));
            plugin.getEventRegistry().registerGlobal(RemoveWorldEvent.class, e -> {
                UUID id = e.getWorld().getWorldConfig().getUuid();
                SUMMONERS.remove(id);
                HANDLED.remove(id);
            });
        } catch (LinkageError failure) {
            LOGGER.at(Level.WARNING).withCause(failure).log(
                    "Phasing: per-player breach time unavailable on this server");
        }
    }

    /** Phasing is on and the temple world (with its lab) is loaded. */
    static boolean breachPhasingActive() {
        return Phasing.isEnabled() && Phasing.isActive(Universe.get().getWorld(TempleLabState.TEMPLE_WORLD_NAME));
    }

    /** Called from {@link Phasing#shutdown()}: removes the inbound summon watcher (F21). */
    static void shutdown() {
        PacketFilter watcher = summonWatcher;
        summonWatcher = null;
        if (watcher != null) {
            try {
                PacketAdapters.deregisterInbound(watcher);
            } catch (IllegalArgumentException | LinkageError ignored) {
                // already gone
            }
        }
    }

    /**
     * Queues the summoner only when vanilla accepted the summon (F7). The watcher runs before the packet's handler
     * ({@code IWorldPacketHandler.registerHandler} then queues {@code PortalPrompt.answer} on the world thread, b258/b297
     * :74-91), so the first task below runs before vanilla's answer and the second one right after it (same task
     * queue). Vanilla accepted when the player's {@code PortalSummonPrompt} was there before and is gone after (a
     * wrong prompt id keeps it, {@code PortalPrompt.answer} :59-64) and the held portal key went down by the summon's
     * one key ({@code PortalDeviceSummonPage.summon} -> {@code decrementItemInHand}); every rejection in
     * {@code answer}/{@code confirm}/{@code computeState} returns before that.
     */
    private static void onSummonConfirmed(@Nonnull PlayerRef player) {
        if (!breachPhasingActive()) {
            return;
        }
        Ref<EntityStore> ref = player.getReference();
        UUID worldId = player.getWorldUuid();
        World world = worldId == null ? null : Universe.get().getWorld(worldId);
        if (ref == null || world == null) {
            return;
        }
        world.execute(() -> {
            if (!ref.isValid() || ref.getStore().getComponent(ref, PortalSummonPrompt.getComponentType()) == null) {
                return;
            }
            int keysBefore = heldPortalKeys(ref);
            world.execute(() -> {
                if (ref.isValid()
                        && keysBefore > 0
                        && ref.getStore().getComponent(ref, PortalSummonPrompt.getComponentType()) == null
                        && heldPortalKeys(ref) == keysBefore - 1) {
                    SUMMONS.add(new BreachTime.Summon(player.getUuid(), worldId, System.nanoTime()));
                }
            });
        });
    }

    /** Quantity of the held item when it is a portal key, else 0. */
    private static int heldPortalKeys(@Nonnull Ref<EntityStore> ref) {
        ItemStack held = InventoryComponent.getItemInHand(ref.getStore(), ref);
        return held == null
                        || held.isEmpty()
                        || held.getItem() == null
                        || held.getItem().getPortalKey() == null
                ? 0
                : held.getQuantity();
    }

    @Nullable
    private static Path marker(@Nonnull World world) {
        Path dir = world.getSavePath();
        return dir == null ? null : dir.resolve(MARKER);
    }

    private static void writeMarker(@Nullable Path marker) {
        if (marker == null) {
            return;
        }
        try {
            Files.writeString(marker, "opener bonus applied\n");
        } catch (IOException failure) {
            LOGGER.at(Level.WARNING).withCause(failure).log("Phasing: could not write %s", marker);
        }
    }

    /**
     * A summoned portal world: {@code PortalDeviceSummonPage.summon} spawns it with {@code setDeleteOnUniverseStart(true)}
     * and the summoning world as return point (b258/b297 :222-227 + {@code InstancesPlugin.spawnInstance}); an
     * instance spawned by a world-event portal ({@code TeleportInstance}) keeps the asset's setting (false for
     * {@code Portals/Portals_Goblins}). Only summoned worlds take a queued summoner.
     */
    private static void onWorldStart(@Nonnull World world) {
        if (!breachPhasingActive() || !world.getWorldConfig().isDeleteOnUniverseStart()) {
            return;
        }
        PortalKey key = portalKey(world);
        if (key == null || !isPhasedBreach(key.getPortalType())) {
            return;
        }
        InstanceWorldConfig instance = InstanceWorldConfig.get(world.getWorldConfig());
        WorldReturnPoint ret = instance == null ? null : instance.getReturnPoint();
        if (ret == null || ret.getWorld() == null) {
            return;
        }
        UUID summoner = SUMMONS.take(ret.getWorld(), System.nanoTime());
        if (summoner != null) {
            SUMMONERS.put(world.getWorldConfig().getUuid(), summoner);
        }
    }

    /**
     * The bonus goes on when the first player is ready in the portal world ({@code PlayerReadyEvent}, world thread):
     * that is where pre.7 starts the portal timer ({@code PortalsPlugin.startPortalTimer} b297 :101/:206-218,
     * {@code PortalRemovalCondition.startTimer} :68-75), so the opener keeps their loading time; on 0.7.7 the timer
     * starts on the first removal tick with a player ({@code TimeoutCondition.shouldRemoveWorld} :50-52) and FT adds to
     * whatever remains. A marker file in the world folder keeps the mark across restarts (F15).
     */
    private static void onReady(@Nonnull PlayerReadyEvent event) {
        World world = event.getPlayer().getWorld();
        if (world == null
                || !breachPhasingActive()
                || HANDLED.contains(world.getWorldConfig().getUuid())) {
            return;
        }
        Ref<EntityStore> ref = event.getPlayerRef();
        PlayerRef entrant =
                ref == null || !ref.isValid() ? null : ref.getStore().getComponent(ref, PlayerRef.getComponentType());
        if (entrant != null) {
            applyBonus(world, entrant.getUuid());
        }
    }

    private static void applyBonus(@Nonnull World world, @Nonnull UUID entrant) {
        UUID worldId = world.getWorldConfig().getUuid();
        PortalKey key = portalKey(world);
        if (key == null || !isPhasedBreach(key.getPortalType()) || HANDLED.contains(worldId)) {
            return;
        }
        PortalWorld portal = world.getEntityStore().getStore().getResource(PortalWorld.getResourceType());
        if (portal == null || !portal.exists() || !portal.hasTimeLimit()) {
            return;
        }
        Path marker = marker(world);
        if (marker != null && Files.exists(marker)) {
            HANDLED.add(worldId);
            LOGGER.at(Level.INFO).log(
                    "Phasing: breach %s already got its opener bonus before a restart", world.getName());
            return;
        }
        if (!HANDLED.add(worldId)) {
            return;
        }
        writeMarker(marker);
        UUID summoner = SUMMONERS.remove(worldId);
        UUID opener = summoner != null ? summoner : entrant;
        int level = Phasing.level(opener, KEY);
        int bonus = extraSeconds(portal.getPortalType(), level);
        int applied = Math.max(0, portal.getTimeLimitSeconds() - key.getTimeLimitSeconds());
        int add = BreachTime.secondsToAdd(bonus, applied);
        double before = portal.getRemainingSeconds(world);
        if (add > 0) {
            PortalWorld.setRemainingSeconds(world, before + add, false);
        }
        LOGGER.at(Level.INFO).log(
                "Phasing: breach %s opener %s (%s) level %d bonus %d s, vanilla extra %d s, added %d s, remaining %.0f -> %.0f s",
                world.getName(),
                opener,
                summoner != null ? "summoner" : "first entrant",
                level,
                bonus,
                applied,
                add,
                before,
                portal.getRemainingSeconds(world));
    }

    @Nullable
    private static PortalKey portalKey(@Nonnull World world) {
        PortalWorldConfig config = world.getWorldConfig().getPluginConfig().get(PortalWorldConfig.class);
        return config == null ? null : config.getConfig();
    }

    @Nullable
    private static PortalUpgradesConfig upgrades(@Nullable PortalType type) {
        GameplayConfig gameplay = type == null ? null : type.getGameplayConfig();
        return gameplay == null ? null : gameplay.getPluginConfig().get(PortalUpgradesConfig.class);
    }

    /** The portal type's time upgrades follow the phased console key ({@code PortalsGoblins.json PortalUpgrades}). */
    static boolean isPhasedBreach(@Nullable PortalType type) {
        PortalUpgradesConfig upgrades = upgrades(type);
        return upgrades != null && KEY.equals(upgrades.getUpgradeFlagKey());
    }

    /** Extra seconds of a console level for this portal type, read from the asset like vanilla does. */
    static int extraSeconds(@Nullable PortalType type, int level) {
        PortalUpgradesConfig upgrades = upgrades(type);
        PortalUpgradesConfig.PortalUpgrade upgrade = upgrades == null ? null : upgrades.getUpgrade(level);
        return upgrade == null ? 0 : upgrade.getExtraTimeLimitSeconds();
    }

    private static String openingTimeText(int level) {
        PortalType type = PortalType.getAssetMap().getAsset(BREACH_PORTAL_TYPE);
        int base = type == null ? 0 : type.getTimeLimitSeconds();
        int bonus = extraSeconds(type, level);
        return "Breach console level " + level + ": breaches you open last " + (base + bonus) + " s (" + base + " + "
                + bonus + ").";
    }

    @Nonnull
    static List<PhaseCell> cells() {
        List<PhaseCell> out = new ArrayList<>();
        PhaseCell.Look broken = PhaseCell.Look.of(CONSOLE, null);
        for (int level = 1; level <= 3; level++) {
            out.add(new PhaseCell(
                    CONSOLE_X, CONSOLE_Y, CONSOLE_Z, KEY, level, broken, PhaseCell.Look.of(CONSOLE, "FixedT" + level)));
        }
        return out;
    }
}
