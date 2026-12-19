package com.xytronix.forgottentemple;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hypixel.hytale.assetstore.map.IndexedLookupTableAssetMap;
import com.hypixel.hytale.builtin.weather.WeatherPlugin;
import com.hypixel.hytale.builtin.weather.resources.WeatherResource;
import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.ComponentRegistry;
import com.hypixel.hytale.component.EmptyResourceStorage;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.logger.backend.HytaleLoggerBackend;
import com.hypixel.hytale.protocol.packets.interface_.CustomPage;
import com.hypixel.hytale.server.core.HytaleServer;
import com.hypixel.hytale.server.core.Options;
import com.hypixel.hytale.server.core.asset.HytaleAssetStore;
import com.hypixel.hytale.server.core.asset.LoadAssetEvent;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.EntityEffect;
import com.hypixel.hytale.server.core.asset.type.weather.config.Weather;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.PageManager;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.plugin.PluginBase;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldConfig;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.thread.TickingThread;
import com.xytronix.forgottentemple.settings.TempleSettingsPage;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.logging.LogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Isolated
class TempleWeatherTest {
    private static final String TEMPLE = "Forgotten_Temple";
    private static final String RAIN = "Zone1_Rain";
    private static final String OWNER = "{\"ForcedWeather\":\"Owner_Sky\",\"FreezeTime\":null}";
    private static final String SAVED = "{\"ForcedWeather\":\"Owner_Sky\",\"GameplayConfig\":\"ForgottenTemple_Base\"}";

    @TempDir
    Path dir;

    private Path config;
    private Path primary;
    private Path backup;
    private ForgottenTempleMod mod;
    private final Map<Field, Object> restore = new LinkedHashMap<>();
    private final AtomicReference<Object> shutdown = new AtomicReference<>();
    private final Map<String, World> worlds = new HashMap<>();
    private final ArrayDeque<Runnable> queue = new ArrayDeque<>();
    private final LoadAssetEvent event = new LoadAssetEvent(1);
    private final WeatherMap weather = new WeatherMap();
    private ComponentRegistry<EntityStore> registry;
    private WeatherResource resource;
    private WorldConfig worldConfig;
    private Viewer viewer;

    private static final class WeatherMap extends IndexedLookupTableAssetMap<String, Weather> {
        private final Weather temple = new Weather(TEMPLE);
        private final Weather rain = new Weather(RAIN);
        boolean hasTemple = true;
        Consumer<String> onLookup;

        WeatherMap() {
            super(Weather[]::new);
        }

        @Override
        public Weather getAsset(String key) {
            if (onLookup != null) {
                onLookup.accept(key);
            }
            if (hasTemple && TEMPLE.equalsIgnoreCase(key)) {
                return temple;
            }
            return RAIN.equalsIgnoreCase(key) ? rain : null;
        }

        @Override
        public int getIndex(String key) {
            Weather asset = getAsset(key);
            return asset == null ? Integer.MIN_VALUE : asset == temple ? 1 : 2;
        }
    }

    private static <T> T bare(Class<T> type) throws Exception {
        Field field = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Object unsafe = field.get(null);
        return type.cast(unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, type));
    }

    private void set(Class<?> type, Object instance, String name, Object value) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        if (instance == null && !restore.containsKey(field)) {
            restore.put(field, field.get(null));
        }
        field.set(instance, value);
    }

    @BeforeEach
    void setup() throws Exception {
        config = dir.resolve("config.json");
        primary = Files.createDirectories(dir.resolve("worlds/ForgottenTemple")).resolve("config.json");
        backup = primary.resolveSibling("config.json.bak");
        set(Options.class, null, "optionSet", Options.PARSER.parse());
        var server = bare(HytaleServer.class);
        set(HytaleServer.class, server, "shutdown", shutdown);
        set(HytaleServer.class, null, "instance", server);
        var universe = bare(Universe.class);
        set(Universe.class, universe, "path", dir);
        set(Universe.class, universe, "worlds", worlds);
        set(Universe.class, null, "instance", universe);
        var store = HytaleAssetStore.builder(Weather.class, (IndexedLookupTableAssetMap<String, Weather>) weather)
                .setCodec(Weather.CODEC)
                .setKeyFunction(Weather::getId)
                .setReplaceOnRemove(Weather::new)
                .build();
        set(Weather.class, null, "ASSET_STORE", store);
        mod = bare(ForgottenTempleMod.class);
        set(PluginBase.class, mod, "dataDirectory", dir);
        set(PluginBase.class, mod, "logger", HytaleLogger.get("TempleWeatherTest"));
    }

    @AfterEach
    void cleanup() throws Exception {
        if (viewer != null) {
            viewer.close();
        }
        for (var entry : restore.entrySet()) {
            entry.getKey().set(null, entry.getValue());
        }
        if (registry != null) {
            registry.shutdown();
        }
    }

    private void load() throws Exception {
        var load = ForgottenTempleMod.class.getDeclaredMethod("loadConfig");
        load.setAccessible(true);
        load.invoke(mod);
    }

    private void assetsLoaded() throws Exception {
        var listener = ForgottenTempleMod.class.getDeclaredMethod("onAssetsLoaded", LoadAssetEvent.class);
        listener.setAccessible(true);
        listener.invoke(mod, event);
    }

    private void openWorld() throws Exception {
        World world = bare(World.class);
        var effects = HytaleAssetStore.builder(EntityEffect.class, new IndexedLookupTableAssetMap<>(EntityEffect[]::new))
                .setCodec(EntityEffect.CODEC)
                .setKeyFunction(EntityEffect::getId)
                .setReplaceOnRemove(EntityEffect::new)
                .build();
        set(EntityEffect.class, null, "STORE", effects);
        worldConfig = bare(WorldConfig.class);
        set(WorldConfig.class, worldConfig, "hasChanged", new AtomicBoolean());
        set(World.class, world, "name", "ForgottenTemple");
        set(World.class, world, "worldConfig", worldConfig);
        set(TickingThread.class, world, "currentRun", new AtomicReference<>());
        set(World.class, world, "acceptingTasks", new AtomicBoolean(true));
        set(World.class, world, "taskQueue", queue);
        worlds.put("forgottentemple", world);
        registry = new ComponentRegistry<>();
        var type = registry.registerResource(WeatherResource.class, WeatherResource::new);
        var data = new EntityStore(world);
        var store = registry.addStore(data, EmptyResourceStorage.get());
        set(EntityStore.class, data, "store", store);
        set(World.class, world, "entityStore", data);
        var plugin = bare(WeatherPlugin.class);
        set(WeatherPlugin.class, plugin, "weatherResourceType", type);
        set(WeatherPlugin.class, null, "instance", plugin);
        resource = store.getResource(type);
        worldConfig.setForcedWeather(RAIN);
        resource.setForcedWeather(RAIN);
    }

    private void runTasks() {
        while (!queue.isEmpty()) {
            queue.remove().run();
        }
    }

    private JsonObject settings() throws Exception {
        return JsonParser.parseString(Files.readString(config)).getAsJsonObject();
    }

    @Test
    void failedCopyBlocksSetterAndWeatherSaveUntilCleanReload() throws Exception {
        String original = "{\"Phasing\":{},\"ForcedWeather\":\"Owner_Sky\"}";
        Files.writeString(config, original);
        var permissions = Files.getPosixFilePermissions(dir);
        try {
            Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("r-x------"));
            assumeFalse(Files.isWritable(dir));
            assertTrue(Files.isWritable(config));
            load();
        } finally {
            Files.setPosixFilePermissions(dir, permissions);
        }
        mod.setDebugMode(true);
        assertEquals(original, Files.readString(config));
        assetsLoaded();
        assertEquals(TEMPLE, mod.getForcedWeather());
        mod.setDebugMode(false);
        assertEquals(original, Files.readString(config));
        Files.writeString(config, "{\"ForcedWeather\":\"Zone1_Rain\"}");
        mod.reloadConfig();
        mod.setDebugMode(true);
        assertTrue(settings().get("Debug").getAsBoolean());
        assertEquals(RAIN, settings().get("ForcedWeather").getAsString());
    }

    @Test
    void indeterminateReadBlocksSavesUntilFreshLoadMakesACopy() throws Exception {
        Files.createSymbolicLink(config, config.getFileName());
        load();
        Files.delete(config);
        Files.writeString(config, "broken");
        assetsLoaded();
        mod.setDebugMode(true);
        assertEquals("broken", Files.readString(config));
        mod.reloadConfig();
        try (var copies = Files.newDirectoryStream(dir, "config.json.unreadable-*")) {
            assertEquals("broken", Files.readString(copies.iterator().next()));
        }
        assertEquals(TEMPLE, settings().get("ForcedWeather").getAsString());
    }

    @Test
    void quotedBooleanIsBackedUpAndKeptWhenNormalized() throws Exception {
        String original = "{\"ProtectWorld\":\"FaLsE\",\"Phasing\":\"TRUE\"}";
        Files.writeString(config, original);
        load();
        assetsLoaded();
        try (var copies = Files.newDirectoryStream(dir, "config.json.unreadable-*")) {
            var copy = copies.iterator();
            assertTrue(copy.hasNext());
            assertEquals(original, Files.readString(copy.next()));
        }
        JsonObject saved = settings();
        assertTrue(saved.getAsJsonPrimitive("ProtectWorld").isBoolean());
        assertFalse(saved.get("ProtectWorld").getAsBoolean());
        assertTrue(saved.get("Phasing").getAsBoolean());
    }

    @ParameterizedTest
    @ValueSource(strings = {"failure", "nonfatal", "shutdown", "--shutdown-after-validate", "--generate-asset-schema=schemas", "--generate-config-schema=schemas", "missing-default"})
    void interruptedOrPartialLoadPreservesAllThreeFiles(String mode) throws Exception {
        Files.writeString(config, OWNER);
        Files.writeString(primary, SAVED);
        Files.writeString(backup, SAVED + "\n");
        switch (mode) {
            case "failure" -> event.failed(true, "pack order");
            case "nonfatal" -> event.failed(false, "broken pack");
            case "shutdown" -> shutdown.set("stopping");
            case "missing-default" -> weather.hasTemple = false;
            default -> set(Options.class, null, "optionSet", Options.PARSER.parse(mode));
        }
        load();
        assetsLoaded();
        if (mode.equals("nonfatal") || mode.equals("missing-default")) {
            mod.start();
        }
        assertEquals(OWNER, Files.readString(config));
        assertEquals(SAVED, Files.readString(primary));
        assertEquals(SAVED + "\n", Files.readString(backup));
    }

    @Test
    void partialLoadKeepsUnavailableIdAndUsesKnownSelections() throws Exception {
        openWorld();
        Files.writeString(config, OWNER);
        load();
        event.failed(false, "broken pack");
        assetsLoaded();
        mod.start();
        mod.reloadConfig();
        mod.setDisablePvP(false);
        runTasks();
        assertEquals("Owner_Sky", settings().get("ForcedWeather").getAsString());
        assertEquals(RAIN, worldConfig.getForcedWeather());
        assertEquals(2, resource.getForcedWeatherIndex());
        var reply = new AtomicReference<String>();
        mod.requestWeatherNotice(mod.weatherChoice(), worlds.get("forgottentemple"), reply::set);
        runTasks();
        assertTrue(reply.get().contains("Owner_Sky") && reply.get().contains(RAIN) && reply.get().contains("unavailable"));
        assertTrue(mod.setForcedWeather(TEMPLE));
        runTasks();
        assertEquals(1, resource.getForcedWeatherIndex());
        assertEquals(TEMPLE, settings().get("ForcedWeather").getAsString());
    }

    @Test
    void freshBootDefersCreationAndIncludesEarlyChanges() throws Exception {
        load();
        mod.setDebugMode(true);
        assertTrue(Files.notExists(config));
        assetsLoaded();
        var saved = settings();
        assertTrue(saved.get("Debug").getAsBoolean());
        assertEquals(24, saved.size());
        assertEquals(TEMPLE, saved.get("ForcedWeather").getAsString());
    }

    @Test
    void ownerEditBeforeAssetsLoadedSurvivesEvenWithTheSameTimestamp() throws Exception {
        Files.writeString(config, OWNER);
        load();
        var timestamp = Files.getLastModifiedTime(config);
        String corrected = OWNER.replace("Owner_Sky", RAIN);
        Files.writeString(config, corrected);
        Files.setLastModifiedTime(config, timestamp);
        assetsLoaded();
        mod.setDebugMode(true);
        assertEquals(corrected, Files.readString(config));
        mod.reloadConfig();
        assertEquals(RAIN, mod.getForcedWeather());
        assertEquals(24, settings().size());
    }

    @Test
    void lateEnableValidatesWithoutEditingWorldFilesAndReloadSavesImmediately() throws Exception {
        Files.writeString(config, OWNER);
        Files.writeString(primary, SAVED);
        load();
        mod.start();
        assertEquals(TEMPLE, settings().get("ForcedWeather").getAsString());
        assertEquals(SAVED, Files.readString(primary));
        Files.writeString(config, OWNER.replace("Owner_Sky", "Other_Sky"));
        mod.reloadConfig();
        assertEquals(TEMPLE, settings().get("ForcedWeather").getAsString());
    }

    @Test
    void reloadNeverPublishesAnUncheckedName() throws Exception {
        Files.writeString(config, OWNER.replace("Owner_Sky", RAIN));
        load();
        assetsLoaded();
        Files.writeString(config, OWNER);
        var observed = new AtomicReference<String>();
        weather.onLookup = key -> {
            if (key.equals("Owner_Sky")) {
                observed.set(mod.getForcedWeather());
            }
        };
        mod.reloadConfig();
        assertEquals(RAIN, observed.get());
        assertEquals(TEMPLE, mod.getForcedWeather());
        assertEquals(TEMPLE, settings().get("ForcedWeather").getAsString());
    }

    @Test
    void changingPvpDoesNotUndoStockWeather() throws Exception {
        Files.writeString(config, "{\"FreezeTime\":null}");
        load();
        assetsLoaded();
        openWorld();
        mod.setDisablePvP(false);
        runTasks();
        assertTrue(worldConfig.isPvpEnabled());
        assertEquals(RAIN, worldConfig.getForcedWeather());
        assertEquals(2, resource.getForcedWeatherIndex());
    }

    @Test
    void repeatedChoiceRestoresWeatherWithoutResaving() throws Exception {
        load();
        assetsLoaded();
        openWorld();
        Files.writeString(config, OWNER);
        assertTrue(mod.setForcedWeather(TEMPLE));
        runTasks();
        assertEquals(1, resource.getForcedWeatherIndex());
        assertEquals(TEMPLE, worldConfig.getForcedWeather());
        assertEquals(OWNER, Files.readString(config));
        assertTrue(mod.setForcedWeather(null));
        runTasks();
        resource.setForcedWeather(RAIN);
        assertTrue(mod.setForcedWeather(null));
        runTasks();
        assertEquals(Weather.UNKNOWN_ID, resource.getForcedWeatherIndex());
    }

    @Test
    void validCommandIdKeepsOwnersSpelling() throws Exception {
        load();
        assetsLoaded();
        assertTrue(mod.setForcedWeather("zone1_rain"));
        assertEquals("zone1_rain", settings().get("ForcedWeather").getAsString());
        assertFalse(mod.setForcedWeather("absent"));
        assertEquals("zone1_rain", mod.getForcedWeather());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void absentWeatherPluginOrResourceDoesNotPreventWorldUpdates(boolean absent) throws Exception {
        Files.writeString(config, "{\"FreezeTime\":null,\"DisablePvP\":false}");
        load();
        assetsLoaded();
        openWorld();
        set(WeatherPlugin.class, null, "instance", absent ? null : bare(WeatherPlugin.class));
        mod.reloadConfig();
        runTasks();
        assertEquals(TEMPLE, worldConfig.getForcedWeather());
        assertTrue(worldConfig.isPvpEnabled());
        assertTrue(worldConfig.consumeHasChanged());
    }

    @Test
    void repairsLegacyTempleButLeavesUnusedBackupAlone() throws Exception {
        Files.writeString(primary, SAVED);
        Files.writeString(backup, SAVED);
        Files.writeString(config, "{\"ForcedWeather\":null}");
        load();
        assetsLoaded();
        assertFalse(JsonParser.parseString(Files.readString(primary)).getAsJsonObject().has("ForcedWeather"));
        assertEquals(SAVED, Files.readString(backup));
    }

    @Test
    void repairsOnlyBackupWhenNoPrimaryOrLegacyConfigExists() throws Exception {
        Files.writeString(backup, SAVED);
        Files.move(primary.getParent(), primary.getParent().resolveSibling("forgottentemple"));
        load();
        assetsLoaded();
        assertEquals(TEMPLE, JsonParser.parseString(Files.readString(dir.resolve("worlds/forgottentemple/config.json.bak")))
                .getAsJsonObject().get("ForcedWeather").getAsString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"other", "active", "link", "legacy-file"})
    void unrelatedOrActiveSaveIsNotRewritten(String mode) throws Exception {
        String original = mode.equals("other") ? OWNER : SAVED;
        switch (mode) {
            case "active" -> openWorld();
            case "link" -> Files.createSymbolicLink(primary, dir.resolve("other.json"));
            case "legacy-file" -> {
                Files.writeString(primary.resolveSibling("config.bson"), original);
                primary = backup;
            }
        }
        Files.writeString(primary, original);
        load();
        assetsLoaded();
        assertEquals(original, Files.readString(primary));
    }

    @Test
    void emptyOrdinaryPrimaryUsesTheBackupWithoutChangingThePrimary() throws Exception {
        Files.createFile(primary);
        Files.writeString(backup, SAVED);
        Files.writeString(config, OWNER.replace("Owner_Sky", RAIN));
        load();
        assetsLoaded();
        assertEquals(0, Files.size(primary));
        assertEquals(RAIN, JsonParser.parseString(Files.readString(backup))
                .getAsJsonObject().get("ForcedWeather").getAsString());
    }

    @Test
    void repeatedNonePreservesAnEmptySettingAndPendingOwnerEdit() throws Exception {
        Files.writeString(config, "{\"ForcedWeather\":\"\"}");
        load();
        assetsLoaded();
        openWorld();
        Files.writeString(config, OWNER);
        assertTrue(mod.setForcedWeather(null));
        runTasks();
        assertEquals(Weather.UNKNOWN_ID, resource.getForcedWeatherIndex());
        assertNull(worldConfig.getForcedWeather());
        assertEquals(OWNER, Files.readString(config));
        assertEquals("", mod.getForcedWeather());
    }

    @ParameterizedTest
    @ValueSource(strings = {"fresh", "{}", "{\"ForcedWeather\":false}", "{\"ForcedWeather\":\"ForgottenTemple_Custom\"}"})
    void absentDefaultUsesDynamicForGeneratedChoices(String input) throws Exception {
        weather.hasTemple = false;
        if (!input.equals("fresh")) {
            Files.writeString(config, input);
        }
        load();
        assetsLoaded();
        mod.setDebugMode(true);
        assertTrue(settings().get("ForcedWeather").isJsonNull());
        assertNull(mod.getForcedWeather());
        Files.writeString(config, input.equals("fresh") ? "{}" : input);
        mod.reloadConfig();
        mod.setDebugMode(true);
        assertTrue(settings().get("ForcedWeather").isJsonNull());
    }

    @Test
    void explicitlyStoredDefaultIsNotAnImplicitFallback() throws Exception {
        weather.hasTemple = false;
        Files.writeString(config, OWNER.replace("Owner_Sky", TEMPLE));
        load();
        assetsLoaded();
        openWorld();
        mod.reloadConfig();
        mod.setDebugMode(true);
        runTasks();
        assertEquals(TEMPLE, settings().get("ForcedWeather").getAsString());
        assertEquals(RAIN, worldConfig.getForcedWeather());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void successfulCopyAfterReadFailureCannotAuthorizeSavingDefaults(boolean reload) throws Exception {
        if (reload) {
            load();
            assetsLoaded();
        }
        Files.writeString(config, "old");
        String replacement = OWNER.replace("Owner_Sky", RAIN);
        var directory = new ReadFailureDirectory(config, replacement);
        set(PluginBase.class, mod, "dataDirectory", directory.directory());
        if (reload) {
            mod.reloadConfig();
        } else {
            load();
            assetsLoaded();
        }
        mod.setDebugMode(true);
        try (var copies = Files.newDirectoryStream(dir, "config.json.unreadable-*")) {
            assertEquals(replacement, Files.readString(copies.iterator().next()));
        }
        assertEquals(replacement, Files.readString(config));
        mod.reloadConfig();
        assertEquals(RAIN, mod.getForcedWeather());
        assertEquals(RAIN, settings().get("ForcedWeather").getAsString());
    }

    @Test
    void nonfatalFailureWarnsHowToRecoverAnOfflineTemple() throws Exception {
        Files.writeString(primary, SAVED);
        Files.writeString(config, OWNER.replace("Owner_Sky", RAIN));
        load();
        event.failed(false, "unrelated pack");
        var warnings = new CopyOnWriteArrayList<LogRecord>();
        HytaleLoggerBackend.subscribe(warnings);
        try {
            assetsLoaded();
        } finally {
            HytaleLoggerBackend.unsubscribe(warnings);
        }
        mod.reloadConfig();
        assertEquals(SAVED, Files.readString(primary));
        assertEquals(OWNER.replace("Owner_Sky", RAIN), Files.readString(config));
        assertTrue(warnings.stream().map(LogRecord::getMessage).anyMatch(s -> s.contains("offline")
                && s.contains("backup") && s.contains("restart") && s.contains("normalization")));
    }

    @Test
    void stoppedTempleCannotLoseAnAcceptedSelection() throws Exception {
        load();
        assetsLoaded();
        openWorld();
        set(World.class, worlds.get("forgottentemple"), "acceptingTasks", new AtomicBoolean(false));
        assertTrue(mod.setForcedWeather(RAIN));
        assertEquals(RAIN, settings().get("ForcedWeather").getAsString());
        assertTrue(queue.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"temple", "viewer", "discard"})
    void unavailableNoticeDoesNotBlockPageOrSaving(String stop) throws Exception {
        Files.writeString(config, OWNER);
        load();
        event.failed(false, "pack");
        assetsLoaded();
        openWorld();
        if (stop.equals("temple")) {
            set(World.class, worlds.get("forgottentemple"), "acceptingTasks", new AtomicBoolean(false));
        }
        viewer = new Viewer();
        assertTrue(viewer.displayed.get("#WeatherNotice.Text").contains("Owner_Sky"));
        if (stop.equals("viewer")) {
            set(World.class, viewer.ref.getStore().getExternalData().getWorld(), "acceptingTasks", new AtomicBoolean(false));
        }
        if (stop.equals("discard")) {
            queue.clear();
        }
        runTasks();
        viewer.drain();
        if (stop.equals("temple")) {
            assertTrue(viewer.displayed.get("#WeatherNotice.Text").contains("stopping"));
        }
        assertTrue(mod.setForcedWeather(RAIN));
        assertEquals(RAIN, settings().get("ForcedWeather").getAsString());
        viewer.drain();
        if (!stop.equals("viewer")) {
            assertEquals("rain", viewer.displayed.get("#WorldRows[6] #Dropdown.Value"));
            assertEquals("false", viewer.displayed.get("#WeatherNotice.Visible"));
        }
    }

    @Test
    void reapplyingAvailableWeatherClearsStaleNoticeWithoutOverwritingEdits() throws Exception {
        weather.hasTemple = false;
        Files.writeString(config, OWNER.replace("Owner_Sky", TEMPLE));
        load();
        event.failed(false, "pack");
        assetsLoaded();
        openWorld();
        viewer = new Viewer();
        runTasks();
        viewer.drain();
        assertEquals("true", viewer.displayed.get("#WeatherNotice.Visible"));
        Files.writeString(config, OWNER);
        weather.hasTemple = true;
        assertTrue(mod.setForcedWeather(TEMPLE));
        runTasks();
        viewer.drain();
        assertEquals("false", viewer.displayed.get("#WeatherNotice.Visible"));
        assertEquals(OWNER, Files.readString(config));
    }

    private final class Viewer extends PageManager {
        final ArrayDeque<Runnable> tasks = new ArrayDeque<>();
        final Map<String, String> displayed = new HashMap<>();
        final PlayerRef player = bare(PlayerRef.class);
        final Ref<EntityStore> ref;

        Viewer() throws Exception {
            World world = bare(World.class);
            set(TickingThread.class, world, "currentRun", new AtomicReference<>());
            set(World.class, world, "acceptingTasks", new AtomicBoolean(true));
            set(World.class, world, "taskQueue", tasks);
            Player component = bare(Player.class);
            set(Player.class, component, "pageManager", this);
            var type = registry.registerComponent(Player.class, () -> component);
            var module = bare(EntityModule.class);
            set(EntityModule.class, module, "playerComponentType", type);
            set(EntityModule.class, null, "instance", module);
            var store = registry.addStore(new EntityStore(world), EmptyResourceStorage.get());
            var holder = registry.newHolder();
            holder.addComponent(type, component);
            ref = store.addEntity(holder, AddReason.SPAWN);
            set(PlayerRef.class, player, "entity", ref);
            TempleSettingsPage.open(mod, ref, store, player);
        }

        @Override
        public void updateLegacyCustomPage(CustomPage page) {
            for (var command : page.commands) {
                if (command.selector != null && (command.selector.startsWith("#WeatherNotice.")
                        || command.selector.endsWith("#Dropdown.Value"))) {
                    displayed.put(command.selector, JsonParser.parseString(command.data)
                            .getAsJsonObject().get("0").getAsString());
                }
            }
        }

        void drain() {
            while (!tasks.isEmpty()) {
                tasks.remove().run();
            }
        }

        void close() {
            resetPages(player);
        }
    }

    @Test
    void blockedSaveStillRefreshesAnotherViewersWeather() throws Exception {
        Files.writeString(config, OWNER);
        load();
        Files.writeString(config, "{}");
        event.failed(false, "pack");
        assetsLoaded();
        openWorld();
        viewer = new Viewer();
        runTasks();
        viewer.drain();
        assertEquals("true", viewer.displayed.get("#WeatherNotice.Visible"));
        assertTrue(mod.setForcedWeather(RAIN));
        runTasks();
        viewer.drain();
        assertEquals("{}", Files.readString(config));
        assertEquals("rain", viewer.displayed.get("#WorldRows[6] #Dropdown.Value"));
        assertEquals("false", viewer.displayed.get("#WeatherNotice.Visible"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"available", "dismissed", "superseded"})
    void unavailableNoticeUsesTheTempleQueueAndReturnsToTheCurrentViewer(String mode) throws Exception {
        Files.writeString(config, OWNER);
        load();
        event.failed(false, "pack");
        assetsLoaded();
        openWorld();
        viewer = new Viewer();
        assertFalse(viewer.displayed.get("#WeatherNotice.Text").contains(RAIN));
        worldConfig.setForcedWeather(TEMPLE);
        runTasks();
        assertFalse(viewer.displayed.get("#WeatherNotice.Text").contains(TEMPLE));
        switch (mode) {
            case "dismissed" -> viewer.close();
            case "superseded" -> assertTrue(mod.setForcedWeather(RAIN));
        }
        viewer.drain();
        String notice = viewer.displayed.get("#WeatherNotice.Text");
        if (mode.equals("available")) {
            assertTrue(notice.contains("Owner_Sky") && notice.contains(TEMPLE));
        } else {
            assertFalse(notice.contains(TEMPLE));
        }
    }
}
