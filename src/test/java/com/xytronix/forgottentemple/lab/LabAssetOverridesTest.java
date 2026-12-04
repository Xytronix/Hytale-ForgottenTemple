package com.xytronix.forgottentemple.lab;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class LabAssetOverridesTest {
    private static final Path LAB = Path.of("src/main/resources/Server/Item/Items/Puzzles/Goblins/Lab");
    private static final Path RESYNC =
            Path.of("src/main/resources/Server/Item/RootInteractions/Forgotten_Temple_Persistance_Resync.json");
    private static final Set<String> LAB_KEYS = Set.of(
            "goblin_lab_power",
            "goblin_lab_teleporter",
            "goblin_lab_recipe_a",
            "goblin_lab_recipe_b",
            "goblin_lab_recipe_c");
    private static final List<String> ITEMS = List.of(
            "GoblinLab_Generator",
            "GoblinLab_Teleporter",
            "GoblinLab_Tinkering_Bench_Recipeset_A",
            "GoblinLab_Tinkering_Bench_Recipeset_B",
            "GoblinLab_Tinkering_Bench_Recipeset_C");

    private static JsonObject read(Path file) throws Exception {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    private static void collect(JsonElement element, List<JsonObject> out) {
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            out.add(object);
            for (var entry : object.entrySet()) {
                collect(entry.getValue(), out);
            }
        } else if (element.isJsonArray()) {
            for (JsonElement child : (JsonArray) element) {
                collect(child, out);
            }
        }
    }

    private static List<JsonObject> nodes(Path file) throws Exception {
        List<JsonObject> out = new ArrayList<>();
        collect(read(file), out);
        return out;
    }

    private static String string(JsonObject node, String key) {
        return node.has(key) && node.get(key).isJsonPrimitive() ? node.get(key).getAsString() : null;
    }

    private static List<Path> overrides() {
        List<Path> files = new ArrayList<>();
        for (String item : ITEMS) {
            files.add(LAB.resolve(item + ".json"));
        }
        files.add(RESYNC);
        return files;
    }

    @Test
    void noOverrideReadsALabProgressionKeyFromTheUniverseFlags() throws Exception {
        for (Path file : overrides()) {
            assertTrue(Files.isRegularFile(file), file.toString());
            for (JsonObject node : nodes(file)) {
                if ("GameFlagCondition".equals(string(node, "Type"))) {
                    assertFalse(LAB_KEYS.contains(string(node, "Key")), file + " " + node);
                }
                if ("ForgottenTemple_LabCondition".equals(string(node, "Type"))) {
                    assertTrue(LAB_KEYS.contains(string(node, "Key")), file + " " + node);
                }
            }
        }
    }

    @Test
    void resyncChecksEveryLabSignalThroughTheTempleCondition() throws Exception {
        long conditions = nodes(RESYNC).stream()
                .filter(node -> "ForgottenTemple_LabCondition".equals(string(node, "Type")))
                .count();
        assertEquals(4, conditions);
    }

    @Test
    void generatorKeepsItsServerWideFirstUseBranch() throws Exception {
        List<JsonObject> nodes = nodes(LAB.resolve("GoblinLab_Generator.json"));
        assertTrue(nodes.stream()
                .anyMatch(node -> "GameFlagCondition".equals(string(node, "Type"))
                        && "goblin_lab_generator_found".equals(string(node, "Key"))));
        assertTrue(nodes.stream()
                .anyMatch(node -> "SetGameFlag".equals(string(node, "Type"))
                        && "goblin_lab_generator_found".equals(string(node, "Key"))));
        assertTrue(nodes.stream().anyMatch(node -> "GlobalEventStartInteraction".equals(string(node, "Type"))));
    }

    private static boolean preReleaseLine() {
        try {
            Class.forName("com.xytronix.forgottentemple.lab.TempleLabUpgradeSupplier");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    private static long count(Path file, String key, String value) throws Exception {
        return nodes(file).stream()
                .filter(node -> value.equals(string(node, key)))
                .count();
    }

    @Test
    void everyLabItemOverrideHasTheShapeOfItsLine() throws Exception {
        boolean pre = preReleaseLine();
        for (String item : ITEMS) {
            Path file = LAB.resolve(item + ".json");
            if (pre) {
                assertEquals(1, count(file, "Id", "ForgottenTemple_LabUpgrade"), item);
                assertEquals(0, count(file, "Type", "ForgottenTemple_LabCondition"), item);
                for (JsonObject node : nodes(file)) {
                    if ("ForgottenTemple_LabUpgrade".equals(string(node, "Id"))) {
                        assertTrue(node.has("GameFlagIdForUpgradeSignal"), item);
                        assertEquals(
                                0, node.get("GameFlagLevelForUpgradeSignal").getAsInt(), item);
                        assertTrue(node.has("TriggerVolumeUpgradeSignal"), item);
                    }
                }
            } else {
                assertEquals(2, count(file, "Type", "ForgottenTemple_LabCondition"), item);
                assertEquals(0, count(file, "Id", "ForgottenTemple_LabUpgrade"), item);
            }
        }
    }

    @Test
    void eachUngatedLabStationHasExactlyOneUpgrade() throws Exception {
        for (String item : ITEMS) {
            JsonObject augment = read(LAB.resolve(item + ".json"))
                    .getAsJsonObject("BlockType")
                    .getAsJsonObject("BlockEntity")
                    .getAsJsonObject("Components")
                    .getAsJsonObject("AugmentBlock");
            assertEquals(1, augment.getAsJsonArray("Upgrades").size(), item);
        }
    }

    @Test
    void startupWarningCoversOnlyFlagsTheTempleIgnores() {
        assertTrue(TempleLabState.isIgnoredFlag("goblin_lab_power"));
        assertTrue(TempleLabState.isIgnoredFlag("goblin_lab_recipe_c"));
        assertFalse(TempleLabState.isIgnoredFlag("goblin_breach_duration"));
        assertFalse(TempleLabState.isIgnoredFlag("goblin_lab_gate"));
        assertFalse(TempleLabState.isIgnoredFlag("goblin_lab_generator_found"));
        assertFalse(TempleLabState.isIgnoredFlag("goblin_breach_difficulty"));
    }
}
