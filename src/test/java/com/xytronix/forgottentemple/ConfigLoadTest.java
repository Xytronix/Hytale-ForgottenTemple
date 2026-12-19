package com.xytronix.forgottentemple;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ConfigLoadTest {
    @TempDir
    Path dir;

    private static Object field(ForgottenTempleMod.ModConfig config, String name) throws Exception {
        var field = ForgottenTempleMod.ModConfig.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(config);
    }

    @Test
    void oneWrongTypeResetsOnlyThatSetting() throws Exception {
        var parsed = ForgottenTempleMod.parseConfig(
                "{\"GodMode\": true, \"Phasing\": {\"on\": true}, \"FreezeTime\": \"night\", \"DisablePvP\": false}");
        assertNull(parsed.unreadable());
        assertEquals(java.util.Set.of("Phasing"), parsed.wrongTypes().keySet());
        assertEquals(true, field(parsed.config(), "godMode"));
        assertEquals(false, field(parsed.config(), "phasing"));
        assertEquals("night", field(parsed.config(), "freezeTime"));
        assertEquals(false, field(parsed.config(), "disablePvP"));
        assertTrue(parsed.problem().contains("Phasing"), parsed.problem());
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"yes\"", "\"1\"", "\"\"", "null", "1", "[]", "{}"})
    void invalidBooleanCannotDisableProtection(String token) throws Exception {
        var parsed = ForgottenTempleMod.parseConfig(
                "{\"ProtectWorld\":" + token + ",\"Phasing\":{},\"GodMode\":true,\"Unknown\":true}");
        assertEquals(true, field(parsed.config(), "protectWorld"));
        assertEquals(true, field(parsed.config(), "godMode"));
        assertEquals(Set.of("ProtectWorld", "Phasing"), parsed.wrongTypes().keySet());
        assertTrue(parsed.problem().contains("ProtectWorld"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"true", "false", "0", "1e300", "[]", "{}"})
    void nonStringsAreNotConvertedToSettingText(String token) throws Exception {
        var parsed = ForgottenTempleMod.parseConfig(
                "{\"ForcedWeather\":%s,\"FreezeTime\":%s,\"TempleLayout\":%s,\"Debug\":true}".formatted(token, token, token));
        assertEquals(Set.of("ForcedWeather", "FreezeTime", "TempleLayout"), parsed.wrongTypes().keySet());
        assertEquals("Forgotten_Temple", field(parsed.config(), "forcedWeather"));
        assertEquals("instance", field(parsed.config(), "freezeTime"));
        assertEquals(TempleLayout.DEFAULT.configName(), field(parsed.config(), "templeLayout"));
        assertEquals(true, field(parsed.config(), "debug"));
    }

    @Test
    void onlyWeatherAndTimeAcceptNull() throws Exception {
        var parsed = ForgottenTempleMod.parseConfig(
                "{\"ForcedWeather\":null,\"FreezeTime\":null,\"TempleLayout\":null,\"ProtectWorld\":null}");
        assertNull(field(parsed.config(), "forcedWeather"));
        assertNull(field(parsed.config(), "freezeTime"));
        assertEquals(TempleLayout.DEFAULT.configName(), field(parsed.config(), "templeLayout"));
        assertEquals(true, field(parsed.config(), "protectWorld"));
        assertEquals(Set.of("TempleLayout", "ProtectWorld"), parsed.wrongTypes().keySet());
    }

    @Test
    void quotedBooleansArePreservedAndReportedAlongsideRejectedKeys() throws Exception {
        var parsed = ForgottenTempleMod.parseConfig(
                "{\"ProtectWorld\":\"FALSE\",\"Phasing\":\"True\",\"FreezeTime\":false,\"ForcedWeather\":\"true\"}");
        assertEquals(false, field(parsed.config(), "protectWorld"));
        assertEquals(true, field(parsed.config(), "phasing"));
        assertEquals("true", field(parsed.config(), "forcedWeather"));
        assertEquals(Set.of("FreezeTime"), parsed.wrongTypes().keySet());
        assertTrue(parsed.problem().contains("ProtectWorld"));
        assertTrue(parsed.problem().contains("Phasing"));
    }

    @Test
    void syntaxErrorAndEmptyFileAreReported() {
        var broken = ForgottenTempleMod.parseConfig("{\"GodMode\": true, \"FreezeTime\": \"ni");
        assertNotNull(broken.unreadable());
        assertNotNull(broken.problem());
        var empty = ForgottenTempleMod.parseConfig("  \n");
        assertEquals("config.json is empty", empty.unreadable());
        assertNotNull(ForgottenTempleMod.parseConfig("[]").unreadable());
    }

    @Test
    void goodAndMigratedFilesHaveNoProblem() throws Exception {
        var parsed = ForgottenTempleMod.parseConfig("{\"ProtectMerchant\": false, \"ProtectResidents\": false}");
        assertNull(parsed.problem());
        assertFalse(parsed.notes().isEmpty());
        assertEquals(false, field(parsed.config(), "protectTempleNPCs"));
        assertNull(ForgottenTempleMod.parseConfig("{\"ForcedWeather\": null}").problem());
    }

    @Test
    void secondCopyDoesNotReplaceTheFirst() throws Exception {
        Path file = dir.resolve("config.json");
        Files.writeString(file, "first");
        Path one = ForgottenTempleMod.keepUnreadableCopy(file);
        Files.writeString(file, "second");
        Path two = ForgottenTempleMod.keepUnreadableCopy(file);
        assertNotEquals(one, two);
        assertTrue(one.getFileName().toString().startsWith("config.json.unreadable-"));
        assertEquals("first", Files.readString(one));
        assertEquals("second", Files.readString(two));
    }
}
