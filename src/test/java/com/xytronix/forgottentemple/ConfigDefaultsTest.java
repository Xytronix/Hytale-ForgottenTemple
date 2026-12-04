package com.xytronix.forgottentemple;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class ConfigDefaultsTest {
    private static ForgottenTempleMod.ModConfig load(String json) {
        return ForgottenTempleMod.GSON.fromJson(json, ForgottenTempleMod.ModConfig.class);
    }

    private static Object field(ForgottenTempleMod.ModConfig config, String name) throws Exception {
        var field = ForgottenTempleMod.ModConfig.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(config);
    }

    @Test
    void configFromBeforeTheNewKeysGetsTheirDefaults() throws Exception {
        var config = load("{\"GodMode\": false, \"DisableFallDamage\": false, \"NPCDamageable\": true}");
        assertEquals(true, field(config, "protectStations"));
        assertEquals(true, field(config, "protectPortals"));
        assertEquals(false, field(config, "allowBreakPortals"));
        assertEquals(true, field(config, "protectTempleNPCs"));
        assertEquals(true, field(config, "godModeAtSpawn"));
        assertEquals(true, field(config, "protectNPCsAtSpawn"));
        assertEquals(false, field(config, "godMode"));
        assertEquals(false, field(config, "disableFallDamage"));
        assertEquals(true, field(config, "npcDamageable"));
    }

    @Test
    void newConfigFreezesTimeAtTheInstanceDefault() throws Exception {
        assertEquals("instance", field(load("{}"), "freezeTime"));
        assertEquals(LocalTime.of(8, 0), ForgottenTempleMod.parseTimeString("instance"));
        assertEquals(LocalTime.of(3, 0), ForgottenTempleMod.parseTimeString("night"));
    }

    @Test
    void savedTimeIsKept() throws Exception {
        assertEquals("night", field(load("{\"FreezeTime\": \"night\"}"), "freezeTime"));
        assertEquals("14:30", field(load("{\"FreezeTime\": \"14:30\"}"), "freezeTime"));
    }

    @Test
    void unfrozenTimeAndDynamicWeatherSurviveASaveAndLoad() throws Exception {
        var config = load("{\"FreezeTime\": null, \"ForcedWeather\": null}");
        var reloaded = load(ForgottenTempleMod.GSON.toJson(config));
        assertNull(field(reloaded, "freezeTime"));
        assertNull(field(reloaded, "forcedWeather"));
    }
}
