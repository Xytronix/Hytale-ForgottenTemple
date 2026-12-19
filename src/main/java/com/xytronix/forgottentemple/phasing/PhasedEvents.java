package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.builtin.adventure.worldevents.GlobalWorldEventManager;
import com.hypixel.hytale.builtin.adventure.worldevents.WorldEventManager;
import com.hypixel.hytale.builtin.adventure.worldevents.WorldEventRecord;
import com.hypixel.hytale.builtin.adventure.worldevents.WorldEventsConfig;
import com.hypixel.hytale.builtin.adventure.worldevents.action.EventAction;
import com.hypixel.hytale.builtin.adventure.worldevents.action.EventStartAction;
import com.hypixel.hytale.builtin.adventure.worldevents.condition.location.EventLocation;
import com.hypixel.hytale.builtin.adventure.worldevents.context.LocationContext;
import com.hypixel.hytale.builtin.adventure.worldevents.event.WorldEvent;
import com.hypixel.hytale.builtin.gameflags.GameFlagsResource;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.packets.interface_.EventTitleStyle;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.EventTitleUtil;
import com.xytronix.forgottentemple.interaction.TempleReturnPoints;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.ToIntFunction;
import java.util.logging.Level;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import org.joml.Vector3d;

public final class PhasedEvents {
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();

    static final String GENERATOR_FOUND_FLAG = "goblin_lab_generator_found";
    static final UUID FIRST_EVENT_ID = UUID.fromString("e3f1c5d2-4b6a-4f8e-9c3b-1a2b3c4d5e6f");
    static final UUID PERPETUAL_EVENT_ID = UUID.fromString("60fb3b60-0403-4475-8478-b71d817aca83");
    static final String COPY_EVENT = "ForgottenTemple_Goblin_Breach_Copy_Event";

    private static volatile BreachCopyOwners copyOwners;

    private static final ThreadLocal<UUID> PENDING_OWNER = new ThreadLocal<>();
    private static volatile UUID firstOwner;
    private static volatile Path ownerFile;

    private PhasedEvents() {}

    static void register(@Nonnull JavaPlugin plugin) {
        plugin.getCodecRegistry(EventLocation.Config.TYPE_CODEC)
                .register(EventPlayerLocation.ID, EventPlayerLocation.Config.class, EventPlayerLocation.Config.CODEC);
        plugin.getCodecRegistry(EventAction.TYPE_CODEC)
                .register(FirstBreachEndAction.ID, FirstBreachEndAction.class, FirstBreachEndAction.CODEC);
        ownerFile = plugin.getDataDirectory().resolve("phasing-first-breach.txt");
        firstOwner = readOwner(ownerFile);
        BreachCopyOwners owners = new BreachCopyOwners(
                plugin.getDataDirectory().resolve("phasing-breach-copies.txt"),
                message -> LOGGER.at(Level.WARNING).log("%s", message));
        copyOwners = owners;
        plugin.getEntityStoreRegistry().registerSystem(new BreachCopySystem(owners));
        PhasedUpgradeInteraction.addListener((actor, player, world, key, level) -> {
            if (LabStations.POWER.equals(key) && level >= 1) {
                onGeneratorPowered(actor, player, world);
            }
        });
    }

    enum Start {
        FIRST,
        COPY,
        EXCLUDED
    }

    static Start decide(int generatorFoundLevel, double nearestEventDistanceSq, int exclusionRadius) {
        if (generatorFoundLevel <= 0) {
            return Start.FIRST;
        }
        if (exclusionRadius > 0
                && nearestEventDistanceSq >= 0
                && nearestEventDistanceSq < (double) exclusionRadius * exclusionRadius) {
            return Start.EXCLUDED;
        }
        return Start.COPY;
    }

    @Nullable
    static Set<UUID> powered(@Nonnull Iterable<UUID> present, @Nonnull ToIntFunction<UUID> powerLevel) {
        Set<UUID> result = new HashSet<>();
        for (UUID player : present) {
            if (powerLevel.applyAsInt(player) >= 1) {
                result.add(player);
            }
        }
        return result.isEmpty() ? null : result;
    }

    @Nullable
    static Set<UUID> poweredAmong(@Nonnull Set<UUID> present) {
        return powered(present, player -> Phasing.level(player, LabStations.POWER));
    }

    @Nullable
    static UUID firstOwner() {
        return firstOwner;
    }

    @Nullable
    static UUID pendingOwner() {
        return PENDING_OWNER.get();
    }

    public static void onGeneratorPowered(
            @Nonnull Ref<EntityStore> actor, @Nonnull PlayerRef player, @Nonnull World templeWorld) {
        if (!Phasing.isEnabled()) {
            return;
        }
        UUID uuid = player.getUuid();
        GameFlagsResource flags = GameFlagsResource.get();
        if (decide(flags.getLevel(GENERATOR_FOUND_FLAG), -1, 0) == Start.FIRST) {
            startFirst(player, flags);
            return;
        }
        World main = Universe.get().getDefaultWorld();
        if (main == null) {
            return;
        }
        main.execute(() -> {
            Store<EntityStore> store = main.getEntityStore().getStore();
            Vector3d near = mainWorldPosition(player, main, store);
            WorldEventsConfig config =
                    main.getGameplayConfig().getPluginConfig().get(WorldEventsConfig.class);
            int radius = config != null ? config.exclusionRadius() : WorldEventsConfig.DEFAULT_EXCLUSION_RADIUS;
            double nearest = near == null ? -1 : nearestEventDistanceSq(store, near);
            switch (decide(1, nearest, radius)) {
                case EXCLUDED -> {
                    player.sendMessage(Message.raw(
                            "A goblin breach is already open near you; no extra breach was opened for you."));
                    LOGGER.at(Level.INFO).log(
                            "Phasing: no breach copy for %s (event within %d blocks)", player.getUsername(), radius);
                }
                case COPY -> {
                    WorldEvent copy = startCopy(store, uuid);
                    LOGGER.at(Level.INFO).log(
                            "Phasing: breach copy for %s at %s (nearest event %.0f blocks) -> %s",
                            player.getUsername(),
                            near,
                            nearest < 0 ? -1 : Math.sqrt(nearest),
                            copy == null ? "not started" : copy.uuid);
                }
                case FIRST -> {}
            }
        });
    }

    private static void startFirst(@Nonnull PlayerRef player, @Nonnull GameFlagsResource flags) {
        setFirstOwner(player.getUuid());
        flags.raise(GENERATOR_FOUND_FLAG, 1);
        GameFlagsResource.flush();
        boolean started = GlobalWorldEventManager.startEvent(FIRST_EVENT_ID);
        Message message = Message.translation("server.items.GoblinLab_Generator.FirstUse.message");
        for (World world : Universe.get().getWorlds().values()) {
            if (!world.isAlive()) {
                continue;
            }
            for (PlayerRef each : world.getPlayerRefs()) {
                each.sendMessage(message);
            }
        }
        CompletableFuture.delayedExecutor(5, TimeUnit.SECONDS)
                .execute(() -> EventTitleUtil.showEventTitleToUniverse(
                        Message.translation("server.items.GoblinLab_Generator.FirstUse.title.primary"),
                        Message.translation("server.items.GoblinLab_Generator.FirstUse.title.secondary"),
                        EventTitleStyle.Default,
                        null,
                        15f,
                        1.5f,
                        1.5f));
        LOGGER.at(Level.INFO).log(
                "Phasing: %s found the generator first; global first breach %s",
                player.getUsername(), started ? "started" : "already running");
    }

    @Nullable
    static WorldEvent startCopy(@Nonnull Store<EntityStore> store, @Nonnull UUID owner) {
        WorldEvent copy;
        PENDING_OWNER.set(owner);
        try {
            copy = EventStartAction.startEvent(store, new WorldEventRecord(null, COPY_EVENT, true));
        } finally {
            PENDING_OWNER.remove();
        }
        BreachCopyOwners owners = copyOwners;
        if (copy != null && owners != null) {
            owners.put(copy.uuid, owner);
        }
        return copy;
    }

    @Nullable
    private static Vector3d mainWorldPosition(
            @Nonnull PlayerRef player, @Nonnull World main, @Nonnull Store<EntityStore> store) {
        Ref<EntityStore> ref = player.getReference();
        if (ref != null && ref.isValid() && ref.getStore() == store) {
            TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
            if (transform != null) {
                return new Vector3d(transform.getPosition());
            }
        }
        UUID mainId = main.getWorldConfig().getUuid();
        TempleReturnPoints.ReturnPoint point = TempleReturnPoints.getReturnPoint(player.getUuid());
        if (point != null && mainId != null && mainId.equals(point.worldUuid())) {
            return new Vector3d(point.transform().getPosition());
        }
        return null;
    }

    static double nearestEventDistanceSq(@Nonnull Store<EntityStore> store, @Nonnull Vector3d pos) {
        List<org.joml.Vector3i> locations = new ArrayList<>();
        store.getResource(WorldEventManager.getResourceType())
                .forEach(
                        locations,
                        (event, out) -> event.context.forEach(
                                LocationContext.class,
                                out,
                                null,
                                (context, list, ignored) -> list.add(context.location())));
        double best = -1;
        for (org.joml.Vector3i location : locations) {
            double dx = location.x - pos.x;
            double dy = location.y - pos.y;
            double dz = location.z - pos.z;
            double d = dx * dx + dy * dy + dz * dz;
            if (best < 0 || d < best) {
                best = d;
            }
        }
        return best;
    }

    private static void setFirstOwner(@Nonnull UUID owner) {
        firstOwner = owner;
        Path file = ownerFile;
        if (file == null) {
            return;
        }
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, owner.toString());
        } catch (IOException failure) {
            LOGGER.at(Level.WARNING).withCause(failure).log("Phasing: could not save %s", file);
        }
    }

    @Nullable
    private static UUID readOwner(@Nonnull Path file) {
        try {
            return Files.exists(file) ? UUID.fromString(Files.readString(file).strip()) : null;
        } catch (IOException | IllegalArgumentException failure) {
            LOGGER.at(Level.WARNING).log("Phasing: ignoring unreadable %s", file);
            return null;
        }
    }
}
