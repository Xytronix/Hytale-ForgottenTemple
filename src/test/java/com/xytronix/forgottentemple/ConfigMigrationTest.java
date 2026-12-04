package com.xytronix.forgottentemple;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import org.junit.jupiter.api.Test;

class ConfigMigrationTest {
    /** config.json as FT 1.1.1 writes it on a fresh server (every key, defaults; FreezeTime was night). */
    private static final String CONFIG_1_1_1 = """
            {
              "Debug": false,
              "ProtectMerchant": true,
              "ProtectResidents": true,
              "ProtectWildlife": true,
              "ProtectHostiles": false,
              "ProtectTeleporter": true,
              "ProtectElectrumTeleporter": true,
              "ProtectFragmentPortal": true,
              "ProtectEntryPortal": true,
              "ProtectExitPortal": true,
              "AllowBreakEntryPortal": false,
              "AllowBreakExitPortal": false,
              "ProtectMemory": true,
              "ProtectSpawn": true,
              "ProtectWorld": true,
              "DisableMobs": true,
              "DisablePvP": true,
              "DisablePvPAtSpawn": true,
              "DisableFallDamage": true,
              "ItemLoss": false,
              "NPCDamageable": false,
              "GodMode": false,
              "FreezeNPCs": false,
              "WorldClosed": false,
              "ForcedWeather": "Forgotten_Temple",
              "FreezeTime": "night",
              "TempleLayout": "Chapter1"
            }
            """;

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static Object field(JsonObject json, String name) throws Exception {
        var config = ForgottenTempleMod.GSON.fromJson(json, ForgottenTempleMod.ModConfig.class);
        var field = ForgottenTempleMod.ModConfig.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(config);
    }

    private static long warnings(List<ConfigMigration.Note> notes) {
        return notes.stream().filter(ConfigMigration.Note::warning).count();
    }

    @Test
    void releaseConfigKeepsEveryValueAndDropsTheOldKeys() throws Exception {
        JsonObject file = json(CONFIG_1_1_1
                .replace("\"ProtectHostiles\": false", "\"ProtectHostiles\": true")
                .replace("\"GodMode\": false", "\"GodMode\": true"));
        List<ConfigMigration.Note> notes = ConfigMigration.migrate(file);
        assertEquals(0, warnings(notes), notes.toString());
        for (String old : List.of(
                "ProtectMerchant",
                "ProtectResidents",
                "ProtectTeleporter",
                "ProtectElectrumTeleporter",
                "ProtectFragmentPortal",
                "ProtectEntryPortal",
                "ProtectExitPortal",
                "AllowBreakEntryPortal",
                "AllowBreakExitPortal",
                "ProtectMemory",
                "DisablePvPAtSpawn")) {
            assertFalse(file.has(old), old);
        }
        assertEquals(true, field(file, "protectStations"));
        assertEquals(true, field(file, "protectPortals"));
        assertEquals(false, field(file, "allowBreakPortals"));
        assertEquals(true, field(file, "protectTempleNPCs"));
        assertEquals(true, field(file, "protectHostiles"));
        assertEquals(true, field(file, "godMode"));
        assertEquals("night", field(file, "freezeTime"));
        String saved = ForgottenTempleMod.GSON.toJson(
                ForgottenTempleMod.GSON.fromJson(file, ForgottenTempleMod.ModConfig.class));
        for (String gone : List.of("ProtectMerchant", "DisablePvPAtSpawn", "ProtectLattice", "ProtectSeats")) {
            assertFalse(saved.contains("\"" + gone + "\""), gone);
        }
    }

    @Test
    void mergedKeysThatAllAreOffStayOff() throws Exception {
        JsonObject file = json("{\"ProtectEntryPortal\": false, \"ProtectExitPortal\": false,"
                + " \"ProtectElectrumTeleporter\": false, \"ProtectMerchant\": false, \"ProtectResidents\": false,"
                + " \"ProtectTeleporter\": false, \"ProtectFragmentPortal\": false, \"ProtectMemory\": false,"
                + " \"AllowBreakEntryPortal\": true, \"AllowBreakExitPortal\": true}");
        assertEquals(0, warnings(ConfigMigration.migrate(file)));
        assertEquals(false, field(file, "protectPortals"));
        assertEquals(false, field(file, "protectTempleNPCs"));
        assertEquals(false, field(file, "protectStations"));
        assertEquals(true, field(file, "allowBreakPortals"));
    }

    @Test
    void disagreeingMergedKeysGetTheProtectiveDefaultAndOneWarningEach() throws Exception {
        JsonObject file = json("{\"ProtectEntryPortal\": false, \"ProtectExitPortal\": true,"
                + " \"ProtectMerchant\": false, \"ProtectResidents\": true,"
                + " \"ProtectMemory\": false, \"ProtectLattice\": true,"
                + " \"AllowBreakEntryPortal\": true, \"AllowBreakExitPortal\": false}");
        List<ConfigMigration.Note> notes = ConfigMigration.migrate(file);
        assertEquals(4, warnings(notes), notes.toString());
        assertTrue(notes.stream()
                .anyMatch(n -> n.warning()
                        && n.message().contains("ProtectEntryPortal=false")
                        && n.message().contains("ProtectExitPortal=true")));
        assertEquals(true, field(file, "protectPortals"));
        assertEquals(true, field(file, "protectTempleNPCs"));
        assertEquals(true, field(file, "protectStations"));
        assertEquals(false, field(file, "allowBreakPortals"));
    }

    @Test
    void missingKeysGetTheDefaults() throws Exception {
        JsonObject file = json("{\"Debug\": true}");
        assertTrue(ConfigMigration.migrate(file).isEmpty());
        assertEquals(true, field(file, "protectStations"));
        assertEquals(true, field(file, "protectPortals"));
        assertEquals(false, field(file, "allowBreakPortals"));
        assertEquals(true, field(file, "protectTempleNPCs"));
        assertEquals(true, field(file, "godModeAtSpawn"));
        assertEquals(true, field(file, "protectNPCsAtSpawn"));
    }

    @Test
    void oneOldKeyAloneDecides() throws Exception {
        JsonObject file = json("{\"ProtectExitPortal\": false}");
        assertEquals(0, warnings(ConfigMigration.migrate(file)));
        assertEquals(false, field(file, "protectPortals"));
    }

    @Test
    void newKeyWinsOverOldKeys() throws Exception {
        JsonObject file = json("{\"ProtectStations\": true, \"ProtectMemory\": false, \"ProtectLattice\": false}");
        List<ConfigMigration.Note> notes = ConfigMigration.migrate(file);
        assertEquals(0, warnings(notes));
        assertFalse(file.has("ProtectMemory"));
        assertEquals(true, field(file, "protectStations"));
    }

    @Test
    void preReleaseMerchantNameStillMigrates() throws Exception {
        JsonObject file = json("{\"ProtectKlopMerchant\": false, \"ProtectResidents\": false}");
        assertEquals(0, warnings(ConfigMigration.migrate(file)));
        assertFalse(file.has("ProtectKlopMerchant"));
        assertEquals(false, field(file, "protectTempleNPCs"));
        JsonObject both = json("{\"ProtectKlopMerchant\": true, \"ProtectMerchant\": false}");
        ConfigMigration.migrate(both);
        assertEquals(false, field(both, "protectTempleNPCs"), "ProtectMerchant wins over its old name");
    }

    @Test
    void droppedKeysAreRemovedWithOneInfoLineEach() {
        JsonObject file =
                json("{\"DisablePvPAtSpawn\": false, \"DisableFallDamageAtSpawn\": true, \"ProtectSeats\": false}");
        List<ConfigMigration.Note> notes = ConfigMigration.migrate(file);
        assertEquals(3, notes.size());
        assertEquals(0, warnings(notes));
        assertEquals(0, file.size());
    }

    @Test
    void secondLoadChangesNothing() {
        JsonObject file = json(CONFIG_1_1_1);
        ConfigMigration.migrate(file);
        String once = file.toString();
        assertTrue(ConfigMigration.migrate(file).isEmpty());
        assertEquals(once, file.toString());
    }
}
