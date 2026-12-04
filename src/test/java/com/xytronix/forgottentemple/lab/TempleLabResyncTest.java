package com.xytronix.forgottentemple.lab;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TempleLabResyncTest {
    private static List<String> signals(Map<String, Integer> levels) {
        return TempleLabResync.signalsFor(levels).stream()
                .map(TempleLabResync.Signal::toString)
                .toList();
    }

    @Test
    void freshLabSendsNothing() {
        assertEquals(
                List.of(),
                signals(Map.of(
                        "goblin_lab_power",
                        0,
                        "goblin_lab_teleporter",
                        0,
                        "goblin_lab_recipe_a",
                        0,
                        "goblin_lab_recipe_b",
                        0,
                        "goblin_lab_recipe_c",
                        0)));
    }

    @Test
    void upgradedStationsWithoutPowerSendNothing() {
        assertEquals(List.of(), signals(Map.of("goblin_lab_teleporter", 1, "goblin_lab_recipe_a", 1)));
    }

    @Test
    void powerAloneSendsPowerAndSync() {
        assertEquals(
                List.of("GoblinLabPower=On -> RequiresPower=true", "GoblinLabSync=On -> RequiresPower=true"),
                signals(Map.of("goblin_lab_power", 1)));
    }

    @Test
    void upgradedStationsSendTheirSignals() {
        assertEquals(
                List.of(
                        "GoblinLabPower=On -> RequiresPower=true",
                        "GoblinLabSync=On -> RequiresPower=true",
                        "GoblinLabRecipeA=Sync -> GoblinLabRecipeA=true",
                        "GoblinLabRecipeC=Sync -> GoblinLabRecipeC=true",
                        "GoblinLabTeleporter=On -> GoblinLabTeleporter=true"),
                signals(Map.of(
                        "goblin_lab_power",
                        1,
                        "goblin_lab_teleporter",
                        1,
                        "goblin_lab_recipe_a",
                        1,
                        "goblin_lab_recipe_b",
                        0,
                        "goblin_lab_recipe_c",
                        1)));
    }

    @Test
    void markerRoundTrip(@TempDir Path world) throws Exception {
        Path marker = world.resolve(TempleLabResync.MARKER_FILE);
        assertEquals(0, TempleLabResync.readMarker(marker));
        TempleLabResync.writeMarker(marker);
        assertEquals(TempleLabResync.VERSION, TempleLabResync.readMarker(marker));
        Files.writeString(marker, "garbage");
        assertEquals(0, TempleLabResync.readMarker(marker));
    }
}
