package com.xytronix.forgottentemple;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.annotations.SerializedName;
import com.hypixel.hytale.assetstore.AssetPack;
import com.hypixel.hytale.builtin.weather.WeatherPlugin;
import com.hypixel.hytale.codec.lookup.BuilderCodecMapCodec;
import com.hypixel.hytale.codec.lookup.Priority;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.system.ISystem;
import com.hypixel.hytale.event.EventPriority;
import com.hypixel.hytale.logger.sentry.SkipSentryException;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.Options;
import com.hypixel.hytale.server.core.asset.AssetModule;
import com.hypixel.hytale.server.core.asset.LoadAssetEvent;
import com.hypixel.hytale.server.core.asset.type.weather.config.Weather;
import com.hypixel.hytale.server.core.config.CrashRecoveryConfig;
import com.hypixel.hytale.server.core.event.events.player.PlayerConnectEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.modules.time.WorldTimeResource;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldConfig;
import com.hypixel.hytale.server.core.universe.world.events.AllWorldsLoadedEvent;
import com.hypixel.hytale.server.core.universe.world.events.RemoveWorldEvent;
import com.hypixel.hytale.server.core.universe.world.events.StartWorldEvent;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.universe.world.worldgen.provider.IWorldGenProvider;
import com.hypixel.hytale.server.core.util.BsonUtil;
import com.xytronix.forgottentemple.commands.ForgottenTempleCommand;
import com.xytronix.forgottentemple.interaction.ReturnFromTempleInteraction;
import com.xytronix.forgottentemple.interaction.TeleportToTempleInteraction;
import com.xytronix.forgottentemple.interaction.TempleDiscoveryTitle;
import com.xytronix.forgottentemple.interaction.TemplePortalRemovalSystem;
import com.xytronix.forgottentemple.interaction.TempleRejoinGuard;
import com.xytronix.forgottentemple.interaction.TempleReturnPoint;
import com.xytronix.forgottentemple.interaction.TempleReturnPointArrivalSystem;
import com.xytronix.forgottentemple.interaction.TempleReturnPoints;
import com.xytronix.forgottentemple.lab.TempleLab;
import com.xytronix.forgottentemple.lab.TempleLabResync;
import com.xytronix.forgottentemple.lab.TempleLabState;
import com.xytronix.forgottentemple.npc.TempleNpcGroup;
import com.xytronix.forgottentemple.npc.TempleNpcProtection;
import com.xytronix.forgottentemple.npc.TempleNpcs;
import com.xytronix.forgottentemple.protection.TempleBlockBreakSystem;
import com.xytronix.forgottentemple.protection.TempleBlockDamageSystem;
import com.xytronix.forgottentemple.protection.TempleBlockPlaceSystem;
import com.xytronix.forgottentemple.protection.TempleDamageSystem;
import com.xytronix.forgottentemple.protection.TempleExplosionBlockDamageSystem;
import com.xytronix.forgottentemple.protection.TempleNPCDamageSystem;
import com.xytronix.forgottentemple.protection.TempleNpcInvulnerabilitySystem;
import com.xytronix.forgottentemple.protection.TempleProtectionManager;
import com.xytronix.forgottentemple.settings.TempleSettingsPage;
import com.xytronix.forgottentemple.worldgen.ForgottenTempleWorldGenProvider;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.logging.Level;
import org.bson.BsonBoolean;
import org.bson.BsonDocument;
import org.bson.BsonString;

public final class ForgottenTempleMod extends JavaPlugin {

    private static ForgottenTempleMod instance;

    public static ForgottenTempleMod getInstance() {
        return instance;
    }

    private static final String TEMPLE_WORLD_NAME = "ForgottenTemple";
    private static final String TEMPLE_DISPLAY_NAME = "Forgotten Temple";
    private static final String TEMPLE_GENERATOR_TYPE = "ForgottenTemple";
    static final String BASE_GAMEPLAY_CONFIG = "ForgottenTemple_Base";

    private static final String INTERACTION_TELEPORT_TO_TEMPLE = "TeleportToTemple";
    private static final String INTERACTION_RETURN_FROM_TEMPLE = "ReturnFromTemple";

    private static final String CONFIG_FILE_NAME = "config.json";
    static final Gson GSON =
            new GsonBuilder().setPrettyPrinting().serializeNulls().create();
    private static final JsonObject CONFIG_DEFAULTS = GSON.toJsonTree(new ModConfig()).getAsJsonObject();

    private static final String DEFAULT_WEATHER = "Forgotten_Temple";
    private static final String LEGACY_CUSTOM_WEATHER = "ForgottenTemple_Custom";

    private static final String FREEZE_TIME_DAY = "day";
    private static final String FREEZE_TIME_NIGHT = "night";
    static final String FREEZE_TIME_INSTANCE = "instance";
    private static final java.time.LocalTime INSTANCE_TIME = java.time.LocalTime.of(8, 0);

    private Path configPath;
    private byte[] startupConfig;
    private boolean debugMode = false;
    private boolean protectTempleNPCs = true;
    private boolean protectWildlife = true;
    private boolean protectHostiles = false;
    private TempleNpcProtection npcProtection;
    private boolean protectStations = true;
    private boolean protectPortals = true;
    private boolean allowBreakPortals = false;
    private boolean protectSpawn = true;
    private boolean protectWorld = true;
    private boolean disableMobs = true;
    private boolean disablePvP = true;
    private boolean disableFallDamage = true;
    private boolean itemLoss = false;
    private boolean npcDamageable = false;
    private boolean protectNPCsAtSpawn = true;
    private boolean godMode = false;
    private boolean godModeAtSpawn = true;
    private boolean freezeNPCs = false;
    private boolean worldClosed = false;
    private volatile boolean phasing = false;
    private boolean perPlayerMerchantStock = false;
    private enum WeatherAssets { READY, INCOMPLETE, STOPPED }

    public record WeatherChoice(String name, boolean available, boolean implicit) {
        private String effectiveName() {
            return name == null || name.isEmpty() ? null : name;
        }
    }

    private volatile WeatherChoice forcedWeather = new WeatherChoice(DEFAULT_WEATHER, false, true);
    private WeatherAssets weatherAssets;
    private String freezeTime = FREEZE_TIME_INSTANCE;
    private String clockFreezeTime;
    private TempleLayout templeLayout = TempleLayout.DEFAULT;
    private String templeWorldLayout;
    private static final String LEGACY_LAYOUT = "Legacy";

    private TempleProtectionManager protectionManager;

    public ForgottenTempleMod(JavaPluginInit init) {
        super(init);
        instance = this;
    }

    @SuppressWarnings("deprecation")
    @Override
    protected void setup() {
        TempleReturnPoints.enableTeleports();
        getEntityStoreRegistry().registerSystem(new TemplePortalRemovalSystem());
        protectionManager = new TempleProtectionManager();

        registerWorldGenerator();

        registerInteractions();
        TempleLab.register(this);
        com.xytronix.forgottentemple.phasing.Phasing.register(this, this::isPhasing, this::hasGoblinLab);
        TempleReturnPoint.register(getEntityStoreRegistry());
        getEntityStoreRegistry().registerSystem(new TempleReturnPointArrivalSystem());

        registerProtectionSystems();

        loadConfig();
        getEventRegistry().register(LoadAssetEvent.PRIORITY_LOAD_LATE, LoadAssetEvent.class, this::onAssetsLoaded);
        getLogger().at(Level.INFO).log("Goblin Lab phasing is %s", phasing ? "on" : "off");

        getCommandRegistry().registerCommand(new ForgottenTempleCommand(this));
        getLogger().at(Level.INFO).log("Registered /ft command");

        getEventRegistry().registerGlobal(StartWorldEvent.class, event -> handleWorldStart(event.getWorld()));
        getEventRegistry().registerGlobal(RemoveWorldEvent.class, this::handleWorldRemove);
        getEventRegistry().registerGlobal(AllWorldsLoadedEvent.class, this::handleAllWorldsLoaded);
        getEventRegistry().registerGlobal(PlayerDisconnectEvent.class, this::handlePlayerDisconnect);
        getEventRegistry()
                .registerGlobal(PlayerReadyEvent.class, new TempleDiscoveryTitle(protectionManager)::onPlayerReady);
        TempleRejoinGuard rejoinGuard =
                new TempleRejoinGuard(TEMPLE_WORLD_NAME, protectionManager, this::strandedRejoinLanding, getLogger());
        getEventRegistry()
                .registerAsyncGlobal(
                        EventPriority.NORMAL,
                        PlayerConnectEvent.class,
                        future -> future.thenApply(rejoinGuard::onPlayerConnect));
    }

    private void registerProtectionSystems() {
        java.util.function.Supplier<Boolean> debugSupplier = () -> debugMode;

        getEntityStoreRegistry()
                .registerSystem((ISystem<EntityStore>) new TempleBlockDamageSystem(protectionManager, debugSupplier));
        getLogger().at(Level.INFO).log("Registered TempleBlockDamageSystem");

        getEntityStoreRegistry()
                .registerSystem((ISystem<EntityStore>) new TempleBlockBreakSystem(protectionManager, debugSupplier));
        getLogger().at(Level.INFO).log("Registered TempleBlockBreakSystem");

        getEntityStoreRegistry()
                .registerSystem((ISystem<EntityStore>) new TempleBlockPlaceSystem(protectionManager, debugSupplier));
        getLogger().at(Level.INFO).log("Registered TempleBlockPlaceSystem");

        getEntityStoreRegistry().registerSystem((ISystem<EntityStore>) new TempleDamageSystem(
                protectionManager,
                () -> disablePvP,
                () -> disableFallDamage,
                () -> godMode,
                () -> godModeAtSpawn,
                debugSupplier));
        getLogger().at(Level.INFO).log("Registered TempleDamageSystem");

        getEntityStoreRegistry().registerSystem((ISystem<EntityStore>)
                new TempleExplosionBlockDamageSystem(protectionManager, debugSupplier));
        getLogger().at(Level.INFO).log("Registered TempleExplosionBlockDamageSystem");

        registerNpcDamageSystem(debugSupplier);
    }

    private void registerNpcDamageSystem(java.util.function.Supplier<Boolean> debugSupplier) {
        try {
            TempleNpcs npcs = TempleNpcs.resolve();
            npcProtection = new TempleNpcProtection(npcs, () -> npcDamageable, this::isNpcGroupProtected);
            getEntityStoreRegistry().registerSystem((ISystem<EntityStore>) new TempleNPCDamageSystem(
                    protectionManager, npcProtection, () -> protectNPCsAtSpawn, debugSupplier));
            getEntityStoreRegistry().registerSystem((ISystem<EntityStore>)
                    new TempleNpcInvulnerabilitySystem(protectionManager, npcProtection));
            getLogger().at(Level.INFO).log("Registered TempleNPCDamageSystem (%s)", npcs.npcClassName());
        } catch (RuntimeException | LinkageError failure) {
            npcProtection = null;
            getLogger()
                    .at(Level.WARNING)
                    .withCause(failure)
                    .log("NPC damage and temple NPC protection disabled: unsupported NPC API");
        }
    }

    public boolean isNpcGroupProtected(TempleNpcGroup group) {
        return switch (group) {
            case MERCHANTS, RESIDENTS -> protectTempleNPCs;
            case WILDLIFE -> protectWildlife;
            case HOSTILES -> protectHostiles;
        };
    }

    private void applyNpcProtection() {
        TempleNpcProtection protection = npcProtection;
        World templeWorld = Universe.get().getWorld(TEMPLE_WORLD_NAME);
        if (protection != null && templeWorld != null) {
            submitIfRunning(templeWorld, () -> protection.applyAll(templeWorld));
        }
    }

    public void reloadConfig() {
        boolean phasingBefore = phasing;
        loadConfig();
        if (phasing != phasingBefore) {
            com.xytronix.forgottentemple.phasing.Phasing.onEnabledChanged();
        }
        getLogger().at(Level.INFO).log("Configuration reloaded");

        updateProtectionManager();

        World templeWorld = Universe.get().getWorld(TEMPLE_WORLD_NAME);
        if (templeWorld != null) {
            applyTempleWorldConfig(templeWorld, true);
            getLogger().at(Level.INFO).log("Temple world config updated");
        }
        applyNpcProtection();
        TempleSettingsPage.refreshAll();
    }

    private void updateProtectionManager() {
        if (protectionManager != null) {
            protectionManager.updateConfig(
                    protectWorld, protectSpawn, protectStations, protectPortals, allowBreakPortals);
        }
    }

    private void registerWorldGenerator() {
        BuilderCodecMapCodec<IWorldGenProvider> codec = IWorldGenProvider.CODEC;
        codec.register(
                Priority.DEFAULT,
                TEMPLE_GENERATOR_TYPE,
                ForgottenTempleWorldGenProvider.class,
                ForgottenTempleWorldGenProvider.CODEC);
        getLogger().at(Level.INFO).log("Registered ForgottenTemple world generator type");
    }

    private void registerInteractions() {
        getCodecRegistry(Interaction.CODEC)
                .register(
                        INTERACTION_TELEPORT_TO_TEMPLE,
                        TeleportToTempleInteraction.class,
                        TeleportToTempleInteraction.CODEC)
                .register(
                        INTERACTION_RETURN_FROM_TEMPLE,
                        ReturnFromTempleInteraction.class,
                        ReturnFromTempleInteraction.CODEC);

        getLogger().at(Level.INFO).log("Registered temple portal interaction types");
    }

    @Override
    protected void start() {
        if (weatherAssets == null) {
            finishWeatherLoad(null);
        }
        getLogger().at(Level.INFO).log("ForgottenTempleMod started");
    }

    @Override
    protected void shutdown() {
        TempleReturnPoints.disableTeleports();
        com.xytronix.forgottentemple.phasing.Phasing.shutdown();
        getLogger().at(Level.INFO).log("ForgottenTempleMod shutting down");
    }

    private void handleAllWorldsLoaded(AllWorldsLoadedEvent event) {
        ensureTempleWorld();
    }

    private void ensureTempleWorld() {
        Universe universe = Universe.get();
        Path worldPath = universe.getPath().resolve("worlds").resolve(TEMPLE_WORLD_NAME);

        World existing = universe.getWorld(TEMPLE_WORLD_NAME);
        if (existing != null) {
            reportExistingLayout(worldPath);
            getLogger().at(Level.INFO).log("Temple world already loaded: %s", TEMPLE_WORLD_NAME);
            return;
        }

        if (universe.isWorldLoadable(TEMPLE_WORLD_NAME)) {
            reportExistingLayout(worldPath);
            getLogger().at(Level.INFO).log("Loading existing temple world: %s", TEMPLE_WORLD_NAME);
            universe.loadWorld(TEMPLE_WORLD_NAME).exceptionally(ex -> {
                getLogger().at(Level.WARNING).log("Failed to load temple world: %s", ex.getMessage());
                return null;
            });
            return;
        }

        getLogger().at(Level.INFO).log("Creating new temple world: %s", TEMPLE_WORLD_NAME);
        createTempleWorld(universe, worldPath);
    }

    private void createTempleWorld(Universe universe, Path worldPath) {
        AssetPack baseAssetPack = AssetModule.get().getBaseAssetPack();
        if (baseAssetPack == null) {
            getLogger()
                    .at(Level.SEVERE)
                    .log("Cannot create temple: base asset pack is unavailable; no world was created");
            return;
        }
        try {
            TempleWorldTemplate.create(baseAssetPack.getRoot(), worldPath, templeCreationOptions(), templeLayout);
            templeWorldLayout = templeLayout.configName();
            getLogger()
                    .at(Level.INFO)
                    .log(
                            "Temple layout in use: %s (new world from %s)",
                            templeLayout.configName(), templeLayout.templateName());
            universe.loadWorld(TEMPLE_WORLD_NAME).exceptionally(ex -> {
                getLogger().at(Level.SEVERE).withCause(ex).log("Failed to load imported temple world");
                return null;
            });
        } catch (IOException | RuntimeException failure) {
            getLogger()
                    .at(Level.SEVERE)
                    .withCause(failure)
                    .log(
                            "Failed to import temple; existing saves are preserved and no incomplete world will be loaded");
        }
    }

    private BsonDocument templeCreationOptions() {
        BsonDocument options = new BsonDocument()
                .append("GameplayConfig", new BsonString(calculateGameplayConfigName()))
                .append("IsPvpEnabled", BsonBoolean.valueOf(!disablePvP))
                .append("IsSpawningNPC", BsonBoolean.valueOf(!disableMobs))
                .append("IsSpawnMarkersEnabled", BsonBoolean.valueOf(!disableMobs))
                .append("IsAllNPCFrozen", BsonBoolean.valueOf(freezeNPCs));
        boolean paused = freezeTime != null && !freezeTime.isEmpty();
        options.put("IsGameTimePaused", BsonBoolean.valueOf(paused));
        if (paused) {
            java.time.LocalTime time = parseTimeString(freezeTime);
            if (time != null) {
                options.put(
                        "GameTime",
                        new BsonString(time.atDate(java.time.LocalDate.of(1, 1, 1))
                                .toInstant(java.time.ZoneOffset.UTC)
                                .toString()));
            }
        }
        WeatherChoice weather = forcedWeather;
        if (weather.available() && weather.name() != null && !weather.name().isEmpty()) {
            options.put("ForcedWeather", new BsonString(weather.name()));
        }
        return options;
    }

    private void reportExistingLayout(Path worldPath) {
        TempleLayout existingLayout = null;
        try {
            existingLayout = TempleWorldTemplate.existingLayout(worldPath);
        } catch (IOException failure) {
            getLogger().at(Level.WARNING).withCause(failure).log("Cannot read temple template marker");
        }
        templeWorldLayout = existingLayout != null ? existingLayout.configName() : LEGACY_LAYOUT;
        getLogger()
                .at(Level.INFO)
                .log(
                        "Temple layout in use: %s (existing world, config TempleLayout is %s)",
                        templeWorldLayout, templeLayout.configName());
        if (existingLayout == templeLayout) {
            return;
        }
        String reason = existingLayout == null
                ? "was made by a version before 1.1.0 and has no layout marker"
                : "uses the " + existingLayout.configName() + " layout";
        getLogger()
                .at(Level.WARNING)
                .log(
                        "Config TempleLayout is %s but the existing temple %s %s. The existing world is kept as it is. "
                                + "To switch, stop the server, back up the full universe and player data, "
                                + "move this world folder out of worlds and restart. A new temple with a new UUID is then created.",
                        templeLayout.configName(), worldPath, reason);
    }

    private void handleWorldStart(World world) {
        if (world == null) {
            return;
        }

        String worldName = world.getName();
        getLogger().at(Level.INFO).log("World started: %s", worldName);

        if (isTempleWorld(world)) {
            clockFreezeTime = null;
            applyTempleWorldConfig(world, true);
            TempleLabState.warnIgnoredUniverseFlags(getLogger());
            if (hasGoblinLab(world)) {
                TempleLabResync.runOnce(world, getLogger());
            }
        }
    }

    @javax.annotation.Nullable
    private Transform strandedRejoinLanding(World templeWorld, java.util.UUID player, Transform current) {
        if (!hasGoblinLab(templeWorld)) {
            return current == null ? TeleportToTempleInteraction.templeSpawn() : null;
        }
        Transform landing = current != null ? current : TempleRejoinGuard.fragmentPortal();
        Transform phased = com.xytronix.forgottentemple.phasing.Phasing.rejoinLanding(templeWorld, player, landing);
        return current == null || phased != landing ? phased : null;
    }

    private boolean hasGoblinLab(World world) {
        try {
            TempleLayout layout = TempleWorldTemplate.existingLayout(world.getSavePath());
            return layout == null || layout.requiresTriggerVolumes();
        } catch (IOException failure) {
            return true;
        }
    }

    private void handleWorldRemove(RemoveWorldEvent event) {
        if (event == null) {
            return;
        }
        World world = event.getWorld();
        if (world == null || !isTempleWorld(world)) {
            return;
        }

        RemoveWorldEvent.RemovalReason reason = event.getRemovalReason();
        getLogger().at(Level.WARNING).log("Temple world removal requested (%s): %s", reason, world.getName());
    }

    private void handlePlayerDisconnect(PlayerDisconnectEvent event) {
        if (event == null) {
            return;
        }
        PlayerRef playerRef = event.getPlayerRef();
        if (playerRef != null) {
            TempleReturnPoints.clearPlayer(playerRef.getUuid());
        }
    }

    private boolean isTempleWorld(World world) {
        if (world == null) {
            return false;
        }
        return TEMPLE_WORLD_NAME.equalsIgnoreCase(world.getName());
    }

    private void applyTempleWorldConfig(World world, boolean applyWeather) {
        submitIfRunning(world, () -> {
            WorldConfig worldConfig = world.getWorldConfig();
            worldConfig.setDeleteOnUniverseStart(false);
            worldConfig.setDeleteOnRemove(false);
            worldConfig.setSavingConfig(true);
            worldConfig.setSavingPlayers(true);
            worldConfig.setCanSaveChunks(true);
            worldConfig.setDisplayName(TEMPLE_DISPLAY_NAME);
            if (worldConfig.getCrashRecovery() == null) {
                worldConfig.setCrashRecovery(new CrashRecoveryConfig());
            }

            String gameplayConfigName = calculateGameplayConfigName();
            String currentConfig = worldConfig.getGameplayConfig();
            if (!gameplayConfigName.equals(currentConfig)) {
                worldConfig.setGameplayConfig(gameplayConfigName);
                getLogger().at(Level.INFO).log("Applied world rules update");
            }

            if (freezeTime != null && !freezeTime.isEmpty()) {
                worldConfig.setGameTimePaused(true);
                java.time.LocalTime time = parseTimeString(freezeTime);
                if (time != null && !freezeTime.equals(clockFreezeTime)) {
                    clockFreezeTime = freezeTime;
                    Store<EntityStore> store = world.getEntityStore().getStore();
                    WorldTimeResource clock = store.getResource(WorldTimeResource.getResourceType());
                    java.time.Instant now = clock.getGameTime();
                    if (!time.equals(java.time.LocalTime.ofInstant(now, java.time.ZoneOffset.UTC))) {
                        java.time.Instant target = frozenClockTarget(now, time);
                        clock.setGameTime(target, world, store);
                        worldConfig.setGameTime(target);
                        getLogger().at(Level.INFO).log("Frozen time to: %s (%s)", freezeTime, time);
                    }
                } else if (time == null) {
                    getLogger()
                            .at(Level.WARNING)
                            .log(
                                    "Invalid freeze time format: %s (expected 'instance', 'day', 'night', or 'HH:MM')",
                                    freezeTime);
                }
            } else {
                clockFreezeTime = null;
                worldConfig.setGameTimePaused(false);
            }

            worldConfig.setFallDamageEnabled(!disableFallDamage);

            boolean targetSpawning = !disableMobs;
            if (worldConfig.isSpawningNPC() != targetSpawning) {
                worldConfig.setSpawningNPC(targetSpawning);
                if (disableMobs) {
                    getLogger().at(Level.INFO).log("Mob spawning disabled");
                } else {
                    getLogger().at(Level.INFO).log("Mob spawning enabled");
                }
            }
            if (worldConfig.isSpawnMarkersEnabled() != targetSpawning) {
                worldConfig.setIsSpawnMarkersEnabled(targetSpawning);
                if (disableMobs) {
                    getLogger().at(Level.INFO).log("Spawn markers disabled");
                } else {
                    getLogger().at(Level.INFO).log("Spawn markers enabled");
                }
            }

            if (worldConfig.isAllNPCFrozen() != freezeNPCs) {
                worldConfig.setIsAllNPCFrozen(freezeNPCs);
                if (freezeNPCs) {
                    getLogger().at(Level.INFO).log("All NPCs frozen");
                } else {
                    getLogger().at(Level.INFO).log("All NPCs unfrozen");
                }
            }

            if (applyWeather) {
                applyWeather(world);
            }

            worldConfig.setPvpEnabled(!disablePvP);
            if (disablePvP) {
                getLogger().at(Level.INFO).log("PvP disabled globally");
            }

            worldConfig.markChanged();

            getLogger().at(Level.INFO).log("Applied temple world config to: %s", world.getName());
        });
    }

    private void applyWeather(World world) {
        WeatherChoice choice = forcedWeather;
        if (!choice.available()) {
            return;
        }
        String weather = choice.effectiveName();
        world.getWorldConfig().setForcedWeather(weather);
        WeatherPlugin plugin = WeatherPlugin.get();
        var type = plugin == null ? null : plugin.getWeatherResourceType();
        if (type != null) {
            world.getEntityStore().getStore().getResource(type).setForcedWeather(weather);
        }
        if (weather != null) {
            getLogger().at(Level.INFO).log("Forced weather set to: %s", weather);
        } else {
            getLogger().at(Level.INFO).log("Forced weather cleared (dynamic weather)");
        }
    }

    static java.time.Instant frozenClockTarget(java.time.Instant now, java.time.LocalTime time) {
        java.time.Instant target =
                now.truncatedTo(java.time.temporal.ChronoUnit.DAYS).plusNanos(time.toNanoOfDay());
        return target.isBefore(now) ? target.plus(1, java.time.temporal.ChronoUnit.DAYS) : target;
    }

    static java.time.LocalTime parseTimeString(String timeStr) {
        if (timeStr == null || timeStr.isEmpty()) {
            return null;
        }

        if (FREEZE_TIME_DAY.equalsIgnoreCase(timeStr)) {
            return java.time.LocalTime.of(12, 0);
        }
        if (FREEZE_TIME_NIGHT.equalsIgnoreCase(timeStr)) {
            return java.time.LocalTime.of(3, 0);
        }
        if (FREEZE_TIME_INSTANCE.equalsIgnoreCase(timeStr)) {
            return INSTANCE_TIME;
        }

        try {
            return java.time.LocalTime.parse(timeStr, java.time.format.DateTimeFormatter.ofPattern("H:mm"));
        } catch (java.time.format.DateTimeParseException e) {
            try {
                return java.time.LocalTime.parse(timeStr, java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
            } catch (java.time.format.DateTimeParseException e2) {
                return null;
            }
        }
    }

    private synchronized void loadConfig() {
        configPath = null;
        startupConfig = null;
        Path dataDirectory = getDataDirectory();
        try {
            Files.createDirectories(dataDirectory);
        } catch (IOException e) {
            getLogger().at(Level.WARNING).log("Failed to create data directory: %s", e);
            return;
        }
        Path file = dataDirectory.resolve(CONFIG_FILE_NAME);

        ModConfig config = new ModConfig();
        boolean implicitWeather = true;
        boolean writable = true;
        byte[] original = null;
        if (!Files.notExists(file, LinkOption.NOFOLLOW_LINKS)) {
            ParsedConfig parsed;
            try {
                original = Files.readAllBytes(file);
                parsed = parseConfig(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(original)).toString());
            } catch (IOException e) {
                parsed = ParsedConfig.unreadable("cannot read config.json (" + e + ")");
            }
            for (ConfigMigration.Note note : parsed.notes()) {
                getLogger().at(note.warning() ? Level.WARNING : Level.INFO).log("%s", note.message());
            }
            config = parsed.config();
            implicitWeather = parsed.implicitWeather();
            String problem = parsed.problem();
            if (problem != null) {
                try {
                    Path copy = keepUnreadableCopy(file);
                    if (original == null) {
                        writable = false;
                        getLogger().at(Level.WARNING).log("No config data was read. Saving is disabled until /ft reload.");
                    }
                    getLogger()
                            .at(Level.WARNING)
                            .log("Config: %s. The old file is kept as %s", problem, copy.getFileName());
                } catch (IOException e) {
                    writable = false;
                    getLogger()
                            .at(Level.WARNING)
                            .log(
                                    "Config: %s. Could not keep a copy of config.json (%s). Saving is disabled until /ft reload.",
                                    problem, e);
                }
            }
        }

        debugMode = config.debug;
        protectTempleNPCs = config.protectTempleNPCs;
        protectWildlife = config.protectWildlife;
        protectHostiles = config.protectHostiles;
        protectStations = config.protectStations;
        protectPortals = config.protectPortals;
        allowBreakPortals = config.allowBreakPortals;
        protectSpawn = config.protectSpawn;
        protectWorld = config.protectWorld;
        disableMobs = config.disableMobs;
        disablePvP = config.disablePvP;
        disableFallDamage = config.disableFallDamage;
        itemLoss = config.itemLoss;
        npcDamageable = config.npcDamageable;
        protectNPCsAtSpawn = config.protectNPCsAtSpawn;
        godMode = config.godMode;
        godModeAtSpawn = config.godModeAtSpawn;
        freezeNPCs = config.freezeNPCs;
        worldClosed = config.worldClosed;
        phasing = config.phasing;
        perPlayerMerchantStock = config.perPlayerMerchantStock;
        forcedWeather = checkedWeather(config.forcedWeather, implicitWeather || LEGACY_CUSTOM_WEATHER.equals(config.forcedWeather));
        freezeTime = config.freezeTime;
        TempleLayout configuredLayout = TempleLayout.fromConfig(config.templeLayout);
        if (configuredLayout == null) {
            getLogger()
                    .at(Level.WARNING)
                    .log(
                            "Unknown TempleLayout '%s'. Use Chapter1 or Chapter0. Using %s.",
                            config.templeLayout, TempleLayout.DEFAULT.configName());
            configuredLayout = TempleLayout.DEFAULT;
        }
        templeLayout = configuredLayout;

        updateProtectionManager();

        if (writable) {
            configPath = file;
        }
        if (weatherAssets == null) {
            startupConfig = original;
        } else if (weatherAssets == WeatherAssets.READY) {
            saveConfig();
        }
    }

    record ParsedConfig(
            ModConfig config,
            List<ConfigMigration.Note> notes,
            String unreadable,
            Map<String, String> wrongTypes,
            List<String> quotedBooleans,
            boolean implicitWeather) {
        static ParsedConfig unreadable(String reason) {
            return new ParsedConfig(new ModConfig(), List.of(), reason, Map.of(), List.of(), true);
        }

        String problem() {
            if (unreadable != null) {
                return unreadable + ". Every setting uses its default";
            }
            String converted = quotedBooleans.isEmpty()
                    ? ""
                    : "Converted quoted booleans to true or false for " + String.join(", ", quotedBooleans);
            if (wrongTypes.isEmpty()) {
                return converted.isEmpty() ? null : converted;
            }
            StringBuilder keys = new StringBuilder();
            wrongTypes.forEach((key, reason) -> {
                if (keys.length() > 0) {
                    keys.append(", ");
                }
                keys.append(key).append(" (").append(reason).append(')');
            });
            return "wrong value type for " + keys + ". "
                    + (wrongTypes.size() == 1 ? "That setting uses its default" : "Those settings use their defaults")
                    + (converted.isEmpty() ? "" : ". " + converted);
        }
    }

    static ParsedConfig parseConfig(String text) {
        if (text.isBlank()) {
            return ParsedConfig.unreadable("config.json is empty");
        }
        JsonElement json;
        try {
            json = JsonParser.parseString(text);
        } catch (JsonParseException e) {
            return ParsedConfig.unreadable("cannot read config.json (" + e.getMessage() + ")");
        }
        if (!json.isJsonObject()) {
            return ParsedConfig.unreadable("config.json does not hold a JSON object of settings");
        }
        JsonObject object = json.getAsJsonObject();
        List<ConfigMigration.Note> notes = ConfigMigration.migrate(object);
        Map<String, String> wrongTypes = new LinkedHashMap<>();
        List<String> quotedBooleans = new ArrayList<>();
        for (var entry : CONFIG_DEFAULTS.entrySet()) {
            String key = entry.getKey();
            JsonElement value = object.get(key);
            if (value == null || (value.isJsonNull() && (key.equals("ForcedWeather") || key.equals("FreezeTime")))) {
                continue;
            }
            boolean expectsBoolean = entry.getValue().getAsJsonPrimitive().isBoolean();
            if (value.isJsonPrimitive()) {
                var scalar = value.getAsJsonPrimitive();
                if (expectsBoolean ? scalar.isBoolean() : scalar.isString()) {
                    continue;
                }
                if (expectsBoolean && scalar.isString()) {
                    String quoted = scalar.getAsString();
                    if (quoted.equalsIgnoreCase("true") || quoted.equalsIgnoreCase("false")) {
                        object.addProperty(key, Boolean.parseBoolean(quoted));
                        quotedBooleans.add(key);
                        continue;
                    }
                }
            }
            object.remove(key);
            wrongTypes.put(key, expectsBoolean ? "expected a boolean" : "expected a string");
        }
        return new ParsedConfig(
                GSON.fromJson(object, ModConfig.class), notes, null, wrongTypes, quotedBooleans, !object.has("ForcedWeather"));
    }

    static Path keepUnreadableCopy(Path file) throws IOException {
        long stamp = System.currentTimeMillis();
        while (true) {
            Path copy = file.resolveSibling(file.getFileName() + ".unreadable-" + stamp);
            try {
                return Files.copy(file, copy);
            } catch (FileAlreadyExistsException taken) {
                stamp++;
            }
        }
    }

    public static String knownWeather(String name) {
        var store = Weather.getAssetStore();
        Weather weather = store == null ? null : store.getAssetMap().getAsset(name);
        return weather == null ? null : weather.getId();
    }

    private WeatherChoice checkedWeather(String weather, boolean implicit) {
        if (implicit) {
            weather = DEFAULT_WEATHER;
        }
        if (weatherAssets == null || weatherAssets == WeatherAssets.STOPPED) {
            return new WeatherChoice(weather, false, implicit);
        }
        if (weather == null || weather.isEmpty() || knownWeather(weather) != null) {
            return new WeatherChoice(weather, true, implicit);
        }
        if (implicit) {
            return new WeatherChoice(null, true, true);
        }
        if (weatherAssets == WeatherAssets.INCOMPLETE || knownWeather(DEFAULT_WEATHER) == null) {
            return new WeatherChoice(weather, false, false);
        }
        getLogger()
                .at(Level.WARNING)
                .log("Unknown ForcedWeather '%s'. It is not a Hytale weather. Using %s.", weather, DEFAULT_WEATHER);
        return new WeatherChoice(DEFAULT_WEATHER, true, true);
    }

    private void onAssetsLoaded(LoadAssetEvent event) {
        finishWeatherLoad(event);
    }

    private synchronized void finishWeatherLoad(LoadAssetEvent event) {
        var options = Options.getOptionSet();
        if ((event != null && event.isShouldShutdown())
                || HytaleServer.get().isShuttingDown()
                || options.has(Options.SHUTDOWN_AFTER_VALIDATE)
                || options.has(Options.GENERATE_ASSET_SCHEMA)
                || options.has(Options.GENERATE_CONFIG_SCHEMA)) {
            weatherAssets = WeatherAssets.STOPPED;
            startupConfig = null;
            return;
        }
        boolean incomplete = (event != null && !event.getReasons().isEmpty()) || knownWeather(DEFAULT_WEATHER) == null;
        weatherAssets = incomplete ? WeatherAssets.INCOMPLETE : WeatherAssets.READY;
        WeatherChoice pending = forcedWeather;
        forcedWeather = checkedWeather(pending.name(), pending.implicit());
        if (configPath != null && !startupConfigUnchanged()) {
            configPath = null;
            getLogger().at(Level.WARNING).log("Config changed during startup. Keeping the file. Saving is disabled until /ft reload.");
        }
        startupConfig = null;
        if (incomplete) {
            getLogger().at(Level.WARNING).log(
                    "Weather assets may be incomplete. Skipped repairs for ForcedWeather '%s'. Config and temple files were left unchanged. "
                            + "Config normalization is deferred. A temple with invalid saved weather may stay offline. "
                            + "Restore the missing pack or make a backup and correct the world weather offline, then restart.",
                    pending.name());
            return;
        }
        saveConfig();
        if (event != null) {
            repairTempleWeather();
        }
    }

    private boolean startupConfigUnchanged() {
        if (startupConfig == null) {
            return Files.notExists(configPath, LinkOption.NOFOLLOW_LINKS);
        }
        try {
            return Arrays.equals(startupConfig, Files.readAllBytes(configPath));
        } catch (IOException e) {
            getLogger().at(Level.WARNING).log("Cannot recheck config.json: %s", e);
            return false;
        }
    }

    private void repairTempleWeather() {
        Universe universe = Universe.get();
        Path worlds = universe.getPath().resolve("worlds");
        if (universe.getWorld(TEMPLE_WORLD_NAME) != null || !Files.isDirectory(worlds, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try (var paths = Files.newDirectoryStream(worlds, p -> TEMPLE_WORLD_NAME.equalsIgnoreCase(p.getFileName().toString()))) {
            var matches = paths.iterator();
            if (!matches.hasNext()) {
                return;
            }
            Path world = matches.next();
            if (matches.hasNext() || !Files.isDirectory(world, LinkOption.NOFOLLOW_LINKS)) {
                return;
            }
            Path file = world.resolve("config.json");
            boolean missing = Files.notExists(file, LinkOption.NOFOLLOW_LINKS)
                    && Files.notExists(world.resolve("config.bson"), LinkOption.NOFOLLOW_LINKS);
            if (missing || (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) && Files.size(file) == 0)) {
                file = world.resolve("config.json.bak");
            }
            repairSavedWeather(file);
        } catch (IOException e) {
            getLogger().at(Level.WARNING).log("Cannot find the temple world in %s: %s", worlds, e);
        }
    }

    private void repairSavedWeather(Path file) {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try {
            BsonDocument document = BsonUtil.readDocumentNow(file);
            if (document == null || !document.isString("ForcedWeather")) {
                return;
            }
            String saved = document.getString("ForcedWeather").getValue();
            if (knownWeather(saved) != null) {
                return;
            }
            if (!TempleWorldTemplate.isTempleSave(file.getParent(), document)) {
                return;
            }
            String weather = forcedWeather.effectiveName();
            if (weather != null) {
                document.put("ForcedWeather", new BsonString(weather));
            } else {
                document.remove("ForcedWeather");
            }
            Path tmp = Files.createTempFile(file.getParent(), "config", ".tmp");
            try {
                Files.writeString(tmp, document.toJson(BsonUtil.SETTINGS));
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(tmp);
            }
            getLogger()
                    .at(Level.WARNING)
                    .log(
                            "Temple world config %s had the unknown ForcedWeather '%s', which stops the temple world from loading. Replaced it with %s.",
                            file, saved, weather != null ? weather : "dynamic weather");
        } catch (IOException | RuntimeException failure) {
            getLogger()
                    .at(Level.WARNING)
                    .withCause(failure)
                    .log("Cannot check the forced weather in temple world config %s", file);
        }
    }

    private void saveConfig() {
        writeConfig();
        TempleSettingsPage.refreshAll();
    }

    private synchronized void writeConfig() {
        if (configPath == null || weatherAssets == null || weatherAssets == WeatherAssets.STOPPED) {
            return;
        }
        ModConfig config = new ModConfig();
        config.debug = debugMode;
        config.protectTempleNPCs = protectTempleNPCs;
        config.protectWildlife = protectWildlife;
        config.protectHostiles = protectHostiles;
        config.protectStations = protectStations;
        config.protectPortals = protectPortals;
        config.allowBreakPortals = allowBreakPortals;
        config.protectSpawn = protectSpawn;
        config.protectWorld = protectWorld;
        config.disableMobs = disableMobs;
        config.disablePvP = disablePvP;
        config.disableFallDamage = disableFallDamage;
        config.itemLoss = itemLoss;
        config.npcDamageable = npcDamageable;
        config.protectNPCsAtSpawn = protectNPCsAtSpawn;
        config.godMode = godMode;
        config.godModeAtSpawn = godModeAtSpawn;
        config.freezeNPCs = freezeNPCs;
        config.worldClosed = worldClosed;
        config.phasing = phasing;
        config.perPlayerMerchantStock = perPlayerMerchantStock;
        config.forcedWeather = forcedWeather.name();
        config.freezeTime = freezeTime;
        config.templeLayout = templeLayout.configName();
        try (BufferedWriter writer = Files.newBufferedWriter(configPath)) {
            GSON.toJson(config, writer);
        } catch (IOException e) {
            getLogger().at(Level.WARNING).log("Failed to save config: %s", e.getMessage());
        }
    }

    public String getTempleLayout() {
        return templeLayout.configName();
    }

    public String getTempleWorldLayout() {
        return templeWorldLayout;
    }

    public boolean isProtectWorld() {
        return protectWorld;
    }

    public boolean isProtectSpawn() {
        return protectSpawn;
    }

    public boolean isPvPDisabled() {
        return disablePvP;
    }

    public boolean isFallDamageDisabled() {
        return disableFallDamage;
    }

    public boolean isItemLossEnabled() {
        return itemLoss;
    }

    public boolean isNPCDamageable() {
        return npcDamageable;
    }

    public boolean isProtectNPCsAtSpawn() {
        return protectNPCsAtSpawn;
    }

    public boolean isGodModeEnabled() {
        return godMode;
    }

    public boolean isGodModeAtSpawnEnabled() {
        return godModeAtSpawn;
    }

    public boolean isMobsDisabled() {
        return disableMobs;
    }

    public boolean isNPCsFrozen() {
        return freezeNPCs;
    }

    public boolean isWorldClosed() {
        return worldClosed;
    }

    public boolean isPhasing() {
        return phasing;
    }

    public boolean isPerPlayerMerchantStock() {
        return perPlayerMerchantStock;
    }

    public void setPhasing(boolean enabled) {
        if (this.phasing != enabled) {
            this.phasing = enabled;
            saveConfig();
            getLogger().at(Level.INFO).log("Phasing set to: %s", enabled);
            com.xytronix.forgottentemple.phasing.Phasing.onEnabledChanged();
        }
    }

    public void setPerPlayerMerchantStock(boolean enabled) {
        if (this.perPlayerMerchantStock != enabled) {
            this.perPlayerMerchantStock = enabled;
            saveConfig();
            getLogger().at(Level.INFO).log("Per-player merchant stock set to: %s", enabled);
        }
    }

    public String getForcedWeather() {
        return forcedWeather.name();
    }

    public WeatherChoice weatherChoice() {
        return forcedWeather;
    }

    public static boolean submitIfRunning(World world, Runnable task) {
        try {
            world.execute(task);
            return true;
        } catch (SkipSentryException stopped) {
            if (!(stopped.getCause() instanceof IllegalThreadStateException)) {
                throw stopped;
            }
            return false;
        }
    }

    public void requestWeatherNotice(WeatherChoice choice, World viewer, Consumer<String> reply) {
        World temple = Universe.get().getWorld(TEMPLE_WORLD_NAME);
        Consumer<String> deliver = setting -> {
            if (choice == forcedWeather && temple == Universe.get().getWorld(TEMPLE_WORLD_NAME)) {
                reply.accept("Stored weather '" + choice.name() + "' is unavailable. World setting: " + setting);
            }
        };
        if (temple == null) {
            submitIfRunning(viewer, () -> deliver.accept("temple not loaded"));
            return;
        }
        boolean queued = submitIfRunning(temple, () -> {
            String active = temple.getWorldConfig().getForcedWeather();
            String setting = active == null || active.isEmpty() ? "dynamic" : active;
            if (temple == viewer) {
                deliver.accept(setting);
            } else {
                submitIfRunning(viewer, () -> deliver.accept(setting));
            }
        });
        if (!queued && viewer != temple) {
            submitIfRunning(viewer, () -> deliver.accept("temple stopping"));
        }
    }

    public String getFreezeTime() {
        return freezeTime;
    }

    public boolean isDebugMode() {
        return debugMode;
    }

    public void setDebugMode(boolean enabled) {
        if (this.debugMode != enabled) {
            this.debugMode = enabled;
            saveConfig();
        }
    }

    public boolean isProtectTempleNPCs() {
        return protectTempleNPCs;
    }

    public boolean isProtectWildlife() {
        return protectWildlife;
    }

    public boolean isProtectHostiles() {
        return protectHostiles;
    }

    public boolean isProtectStations() {
        return protectStations;
    }

    public boolean isProtectPortals() {
        return protectPortals;
    }

    public boolean isAllowBreakPortals() {
        return allowBreakPortals;
    }

    public void setProtectWorld(boolean protect) {
        if (this.protectWorld != protect) {
            this.protectWorld = protect;
            updateProtectionManager();
            applyToTempleWorld();
            saveConfig();
            getLogger().at(Level.INFO).log("World protection set to: %s", protect);
        }
    }

    public void setDisablePvP(boolean disable) {
        if (this.disablePvP != disable) {
            this.disablePvP = disable;
            applyToTempleWorld();
            saveConfig();
            getLogger().at(Level.INFO).log("PvP disabled set to: %s", disable);
        }
    }

    public void setDisableFallDamage(boolean disable) {
        if (this.disableFallDamage != disable) {
            this.disableFallDamage = disable;
            applyToTempleWorld();
            saveConfig();
            getLogger().at(Level.INFO).log("Fall damage disabled set to: %s", disable);
        }
    }

    public void setDisableMobs(boolean disable) {
        if (this.disableMobs != disable) {
            this.disableMobs = disable;
            applyToTempleWorld();
            saveConfig();
            getLogger().at(Level.INFO).log("Mob spawning disabled set to: %s", disable);
        }
    }

    public void setItemLoss(boolean enabled) {
        if (this.itemLoss != enabled) {
            this.itemLoss = enabled;
            applyToTempleWorld();
            saveConfig();
            getLogger().at(Level.INFO).log("Item loss set to: %s", enabled);
        }
    }

    public void setNPCDamageable(boolean damageable) {
        if (this.npcDamageable != damageable) {
            this.npcDamageable = damageable;
            applyToTempleWorld();
            saveConfig();
            getLogger().at(Level.INFO).log("NPC damageable set to: %s", damageable);
        }
    }

    public void setGodMode(boolean enabled) {
        if (this.godMode != enabled) {
            this.godMode = enabled;
            applyToTempleWorld();
            saveConfig();
            getLogger().at(Level.INFO).log("God mode set to: %s", enabled);
        }
    }

    public void setGodModeAtSpawn(boolean enabled) {
        if (this.godModeAtSpawn != enabled) {
            this.godModeAtSpawn = enabled;
            saveConfig();
            getLogger().at(Level.INFO).log("God mode at spawn set to: %s", enabled);
        }
    }

    public void setProtectNPCsAtSpawn(boolean protect) {
        if (this.protectNPCsAtSpawn != protect) {
            this.protectNPCsAtSpawn = protect;
            saveConfig();
            getLogger().at(Level.INFO).log("NPC protection at spawn set to: %s", protect);
        }
    }

    public void setFreezeNPCs(boolean freeze) {
        if (this.freezeNPCs != freeze) {
            this.freezeNPCs = freeze;
            applyToTempleWorld();
            saveConfig();
            getLogger().at(Level.INFO).log("Freeze NPCs set to: %s", freeze);
        }
    }

    public void setWorldClosed(boolean closed) {
        if (this.worldClosed != closed) {
            this.worldClosed = closed;
            saveConfig();
            getLogger().at(Level.INFO).log("World closed set to: %s", closed);
        }
    }

    public synchronized boolean setForcedWeather(String weather) {
        String normalized = weather == null || weather.trim().isEmpty() ? null : weather.trim();
        if (normalized != null && knownWeather(normalized) == null) {
            return false;
        }
        boolean changed = !Objects.equals(normalized, forcedWeather.effectiveName());
        boolean restored = !forcedWeather.available();
        if (changed || restored) {
            forcedWeather = new WeatherChoice(normalized, true, false);
        }
        World world = Universe.get().getWorld(TEMPLE_WORLD_NAME);
        if (world != null) {
            submitIfRunning(world, () -> {
                applyWeather(world);
                world.getWorldConfig().markChanged();
            });
        }
        if (changed) {
            saveConfig();
            getLogger().at(Level.INFO).log("Forced weather set to: %s", normalized);
        } else if (restored) {
            TempleSettingsPage.refreshAll();
        }
        return true;
    }

    public void setFreezeTime(String time) {
        String normalized = (time == null || time.trim().isEmpty()) ? "" : time.trim();
        boolean changed = !normalized.equals(this.freezeTime == null ? "" : this.freezeTime);
        this.freezeTime = normalized.isEmpty() ? null : normalized;
        World templeWorld = Universe.get().getWorld(TEMPLE_WORLD_NAME);
        if (templeWorld != null) {
            submitIfRunning(templeWorld, () -> clockFreezeTime = null);
            applyTempleWorldConfig(templeWorld, false);
        }
        if (changed) {
            saveConfig();
            getLogger().at(Level.INFO).log("Freeze time set to: %s", freezeTime);
        }
    }

    public void setProtectSpawn(boolean protect) {
        if (this.protectSpawn != protect) {
            this.protectSpawn = protect;
            updateProtectionManager();
            saveConfig();
            getLogger().at(Level.INFO).log("Spawn protection set to: %s", protect);
        }
    }

    public void setProtectWildlife(boolean protect) {
        if (this.protectWildlife != protect) {
            this.protectWildlife = protect;
            applyNpcProtection();
            saveConfig();
            getLogger().at(Level.INFO).log("Temple wildlife protection set to: %s", protect);
        }
    }

    public void setProtectTempleNPCs(boolean protect) {
        if (this.protectTempleNPCs != protect) {
            this.protectTempleNPCs = protect;
            applyNpcProtection();
            saveConfig();
            getLogger().at(Level.INFO).log("Temple NPC protection (merchants and residents) set to: %s", protect);
        }
    }

    public void setProtectHostiles(boolean protect) {
        if (this.protectHostiles != protect) {
            this.protectHostiles = protect;
            applyNpcProtection();
            saveConfig();
            getLogger().at(Level.INFO).log("Temple hostile NPC protection set to: %s", protect);
        }
    }

    public void setProtectStations(boolean protect) {
        if (this.protectStations != protect) {
            this.protectStations = protect;
            updateProtectionManager();
            saveConfig();
            getLogger().at(Level.INFO).log("Station protection set to: %s", protect);
        }
    }

    public void setProtectPortals(boolean protect) {
        if (this.protectPortals != protect) {
            this.protectPortals = protect;
            updateProtectionManager();
            saveConfig();
            getLogger().at(Level.INFO).log("Portal protection set to: %s", protect);
        }
    }

    public void setAllowBreakPortals(boolean allow) {
        if (this.allowBreakPortals != allow) {
            this.allowBreakPortals = allow;
            updateProtectionManager();
            saveConfig();
            getLogger().at(Level.INFO).log("Allow break portals set to: %s", allow);
        }
    }

    private void applyToTempleWorld() {
        World templeWorld = Universe.get().getWorld(TEMPLE_WORLD_NAME);
        if (templeWorld != null) {
            applyTempleWorldConfig(templeWorld, false);
        }
    }

    private String calculateGameplayConfigName() {
        boolean pvpEnabled = !disablePvP;
        boolean buildEnabled = !protectWorld;
        boolean fallDamageEnabled = !disableFallDamage;
        boolean dropEnabled = itemLoss;
        boolean npcDamageEnabled = npcDamageable;
        boolean godModeEnabled = godMode;

        if (!pvpEnabled
                && !buildEnabled
                && !fallDamageEnabled
                && !dropEnabled
                && !npcDamageEnabled
                && !godModeEnabled) {
            return BASE_GAMEPLAY_CONFIG;
        }

        StringBuilder name = new StringBuilder("ForgottenTemple_");
        if (pvpEnabled) name.append("P");
        if (buildEnabled) name.append("B");
        if (fallDamageEnabled) name.append("F");
        if (dropEnabled) name.append("D");
        if (npcDamageEnabled) name.append("N");
        if (godModeEnabled) name.append("G");

        return name.toString();
    }

    static final class ModConfig {
        @SerializedName("Debug")
        private boolean debug = false;

        @SerializedName(ConfigMigration.TEMPLE_NPCS)
        private boolean protectTempleNPCs = true;

        @SerializedName("ProtectWildlife")
        private boolean protectWildlife = true;

        @SerializedName("ProtectHostiles")
        private boolean protectHostiles = false;

        @SerializedName(ConfigMigration.STATIONS)
        private boolean protectStations = true;

        @SerializedName(ConfigMigration.PORTALS)
        private boolean protectPortals = true;

        @SerializedName(ConfigMigration.BREAK_PORTALS)
        private boolean allowBreakPortals = false;

        @SerializedName("ProtectSpawn")
        private boolean protectSpawn = true;

        @SerializedName("ProtectWorld")
        private boolean protectWorld = true;

        @SerializedName("DisableMobs")
        private boolean disableMobs = true;

        @SerializedName("DisablePvP")
        private boolean disablePvP = true;

        @SerializedName("DisableFallDamage")
        private boolean disableFallDamage = true;

        @SerializedName("ItemLoss")
        private boolean itemLoss = false;

        @SerializedName("NPCDamageable")
        private boolean npcDamageable = false;

        @SerializedName("ProtectNPCsAtSpawn")
        private boolean protectNPCsAtSpawn = true;

        @SerializedName("GodMode")
        private boolean godMode = false;

        @SerializedName("GodModeAtSpawn")
        private boolean godModeAtSpawn = true;

        @SerializedName("FreezeNPCs")
        private boolean freezeNPCs = false;

        @SerializedName("WorldClosed")
        private boolean worldClosed = false;

        @SerializedName("Phasing")
        private boolean phasing = false;

        @SerializedName("PerPlayerMerchantStock")
        private boolean perPlayerMerchantStock = false;

        @SerializedName("ForcedWeather")
        private String forcedWeather = "Forgotten_Temple";

        @SerializedName("FreezeTime")
        private String freezeTime = FREEZE_TIME_INSTANCE;

        @SerializedName("TempleLayout")
        private String templeLayout = TempleLayout.DEFAULT.configName();
    }
}
