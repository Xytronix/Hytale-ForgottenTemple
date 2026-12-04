package com.xytronix.forgottentemple.protection;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SpawnAreaDamageTest {

    private static boolean player(boolean fall, boolean atSpawn, boolean god, boolean safe, boolean noFall) {
        return TempleDamageSystem.cancelsPlayerDamage(fall, atSpawn, god, safe, noFall);
    }

    @Test
    void safeSpawnRefusesEveryKindOfDamageOnlyInsideTheSpawnArea() {
        assertEquals(true, player(false, true, false, true, false));
        assertEquals(true, player(true, true, false, true, false), "fall damage at spawn");
        assertEquals(false, player(false, false, false, true, false), "outside");
        assertEquals(false, player(true, false, false, true, false), "fall outside with fall damage on");
        assertEquals(false, player(false, true, false, false, false), "safe off");
    }

    @Test
    void wholeTempleGodModeAndFallDamageCoverTheSpawnAreaToo() {
        assertEquals(true, player(false, true, true, false, false));
        assertEquals(true, player(false, false, true, false, false));
        assertEquals(true, player(true, true, false, false, true));
        assertEquals(true, player(true, false, false, false, true));
        assertEquals(false, player(false, false, false, false, true), "not a fall");
    }

    @Test
    void safeSpawnRefusesPvPWhenAttackerOrVictimIsInTheSpawnArea() {
        assertEquals(true, TempleDamageSystem.cancelsPvP(false, true, true, false), "attacker at spawn");
        assertEquals(true, TempleDamageSystem.cancelsPvP(false, true, false, true), "victim at spawn");
        assertEquals(false, TempleDamageSystem.cancelsPvP(false, true, false, false), "both outside");
        assertEquals(false, TempleDamageSystem.cancelsPvP(false, false, true, true), "safe off");
    }

    @Test
    void wholeTemplePvPOffRefusesPvPEverywhere() {
        assertEquals(true, TempleDamageSystem.cancelsPvP(true, false, false, false));
        assertEquals(true, TempleDamageSystem.cancelsPvP(true, true, false, false));
    }

    @Test
    void spawnNpcProtectionRefusesOnlyPlayersHittingNpcsInsideTheSpawnArea() {
        assertEquals(true, TempleNPCDamageSystem.cancels(false, true, true, true));
        assertEquals(false, TempleNPCDamageSystem.cancels(false, true, true, false));
        assertEquals(false, TempleNPCDamageSystem.cancels(false, true, false, true));
        assertEquals(false, TempleNPCDamageSystem.cancels(false, false, true, true));
    }

    @Test
    void wholeTempleNpcProtectionCoversTheSpawnAreaToo() {
        assertEquals(true, TempleNPCDamageSystem.cancels(true, false, true, true));
        assertEquals(true, TempleNPCDamageSystem.cancels(true, false, true, false));
        assertEquals(true, TempleNPCDamageSystem.cancels(true, false, false, false));
    }
}
