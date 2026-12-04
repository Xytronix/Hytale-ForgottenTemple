package com.xytronix.forgottentemple.phasing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The 1.1.1 Use chain (which can change the shared world) of the craft assets runs only under the FT root's Failed. */
class CraftAssetsTest {
    private static final Path LAB = Path.of("src/main/resources/Server/Item/Items/Puzzles/Goblins/Lab");
    private static final Set<String> WORLD_CHANGING =
            Set.of("SignalNearbyVolumes", "SetGameFlag", "ChangeState", "AugmentCondition", "GameFlagCondition");

    private static boolean containsWorldChanging(JsonElement element) {
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            if (object.has("Type") && WORLD_CHANGING.contains(object.get("Type").getAsString())) {
                return true;
            }
            for (var entry : object.entrySet()) {
                if (containsWorldChanging(entry.getValue())) {
                    return true;
                }
            }
        } else if (element.isJsonArray()) {
            for (JsonElement child : (JsonArray) element) {
                if (containsWorldChanging(child)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void check(String item, String rootType) throws Exception {
        JsonObject block = JsonParser.parseString(Files.readString(LAB.resolve(item + ".json")))
                .getAsJsonObject()
                .getAsJsonObject("BlockType");
        JsonArray roots =
                block.getAsJsonObject("Interactions").getAsJsonObject("Use").getAsJsonArray("Interactions");
        assertEquals(1, roots.size(), item);
        JsonObject root = roots.get(0).getAsJsonObject();
        assertEquals(rootType, root.get("Type").getAsString(), item);
        assertTrue(containsWorldChanging(root.get("Failed")), item + ": the 1.1.1 chain is under Failed");
        JsonObject withoutFailed = root.deepCopy();
        withoutFailed.remove("Failed");
        assertFalse(containsWorldChanging(withoutFailed), item + ": phased branch changes nothing shared");
        JsonObject states = block.getAsJsonObject("State").getAsJsonObject("Definitions");
        for (var state : states.entrySet()) {
            assertFalse(state.getValue().getAsJsonObject().has("Interactions"), item + " state " + state.getKey());
        }
    }

    /** Every SignalNearbyVolumes below {@code element} sits under a ForgottenTemple_SharedLab. */
    private static boolean signalsGuarded(JsonElement element, boolean guarded) {
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            String type = object.has("Type") ? object.get("Type").getAsString() : "";
            if ("SignalNearbyVolumes".equals(type) && !guarded) {
                return false;
            }
            boolean below = guarded || "ForgottenTemple_SharedLab".equals(type);
            for (var entry : object.entrySet()) {
                if (!signalsGuarded(entry.getValue(), below)) {
                    return false;
                }
            }
        } else if (element.isJsonArray()) {
            for (JsonElement child : (JsonArray) element) {
                if (!signalsGuarded(child, guarded)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Test
    void recipeSetsUpgradePerPlayerInFront() throws Exception {
        for (String set : new String[] {"A", "B", "C"}) {
            String item = "GoblinLab_Tinkering_Bench_Recipeset_" + set;
            check(item, PhasedUpgradeInteraction.ID);
            JsonObject root = JsonParser.parseString(Files.readString(LAB.resolve(item + ".json")))
                    .getAsJsonObject()
                    .getAsJsonObject("BlockType")
                    .getAsJsonObject("Interactions")
                    .getAsJsonObject("Use")
                    .getAsJsonArray("Interactions")
                    .get(0)
                    .getAsJsonObject();
            assertEquals(
                    "ForgottenTemple_SharedLab",
                    root.getAsJsonObject("Failed").get("Type").getAsString(),
                    item + ": the 1.1.1 chain runs only while the lab is shared");
            assertTrue(signalsGuarded(root, false), item + ": every volume signal is behind SharedLab");
        }
    }

    @Test
    void benchChecksTheActorsPowerWhilePhased() throws Exception {
        check("GoblinLab_Tinkering_Bench", CraftPhasedInteraction.ID);
    }

    @Test
    void gatewayPaysPerPlayerInFrontOfEveryUseChain() throws Exception {
        JsonObject block = JsonParser.parseString(Files.readString(LAB.resolve("GoblinLab_Fragment_Portal.json")))
                .getAsJsonObject()
                .getAsJsonObject("BlockType");
        java.util.List<JsonObject> holders = new java.util.ArrayList<>();
        holders.add(block);
        for (var state : block.getAsJsonObject("State").getAsJsonObject("Definitions").entrySet()) {
            if (state.getValue().getAsJsonObject().has("Interactions")) {
                holders.add(state.getValue().getAsJsonObject());
            }
        }
        // the block itself plus Spawning, Active, Fixed and ScientistPortal
        assertEquals(5, holders.size());
        for (JsonObject holder : holders) {
            JsonArray roots =
                    holder.getAsJsonObject("Interactions").getAsJsonObject("Use").getAsJsonArray("Interactions");
            assertEquals(1, roots.size());
            JsonObject root = roots.get(0).getAsJsonObject();
            assertEquals(PhasedUpgradeInteraction.ID, root.get("Type").getAsString());
            assertEquals("ForgottenTemple_SharedLab", root.getAsJsonObject("Failed").get("Type").getAsString());
            JsonObject withoutFailed = root.deepCopy();
            withoutFailed.remove("Failed");
            assertFalse(containsWorldChanging(withoutFailed));
        }
    }
}
