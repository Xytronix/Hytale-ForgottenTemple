package com.xytronix.forgottentemple;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Converts config.json files from 1.1.1 and earlier to the grouped options of 1.1.2, in place, before Gson reads the
 * file. The caller saves the config afterwards, so the file then holds only the new keys.
 *
 * <ul>
 *   <li>Merged keys: when every old key present has the same value, the new key gets it; when they differ, the new
 *       key gets its default and a warning names the old keys and values. When the new key is already present, it
 *       wins and the old keys are only removed.
 *   <li>Dropped keys are removed with one info line each.
 * </ul>
 */
final class ConfigMigration {

    static final String STATIONS = "ProtectStations";
    static final String PORTALS = "ProtectPortals";
    static final String BREAK_PORTALS = "AllowBreakPortals";
    static final String TEMPLE_NPCS = "ProtectTempleNPCs";

    /** 1.0.x name of ProtectMerchant (renamed in 1.1.1). */
    static final String LEGACY_MERCHANT_KEY = "ProtectKlopMerchant";

    private record Merge(String newKey, boolean defaultValue, List<String> oldKeys) {}

    private static final List<Merge> MERGES = List.of(
            new Merge(
                    STATIONS,
                    true,
                    List.of("ProtectLattice", "ProtectTeleporter", "ProtectFragmentPortal", "ProtectMemory")),
            new Merge(PORTALS, true, List.of("ProtectEntryPortal", "ProtectExitPortal", "ProtectElectrumTeleporter")),
            new Merge(BREAK_PORTALS, false, List.of("AllowBreakEntryPortal", "AllowBreakExitPortal")),
            new Merge(TEMPLE_NPCS, true, List.of("ProtectMerchant", LEGACY_MERCHANT_KEY, "ProtectResidents")));

    private static final List<Map.Entry<String, String>> DROPPED = List.of(
            Map.entry("DisablePvPAtSpawn", "/ft spawn safe now also refuses PvP in the spawn area"),
            Map.entry("DisableFallDamageAtSpawn", "/ft spawn safe now also refuses fall damage in the spawn area"),
            Map.entry("ProtectSeats", "seats follow /ft protect build and /ft spawn blocks"));

    record Note(boolean warning, String message) {}

    private ConfigMigration() {}

    /** Rewrites {@code json} to the 1.1.2 keys; returns one note per change, empty when nothing changed. */
    static List<Note> migrate(JsonObject json) {
        List<Note> notes = new ArrayList<>();
        if (json.has(LEGACY_MERCHANT_KEY) && json.has("ProtectMerchant")) {
            json.remove(LEGACY_MERCHANT_KEY); // 1.1.1 rule: ProtectMerchant wins over its old name
        }
        for (Merge merge : MERGES) {
            Map<String, JsonElement> old = new LinkedHashMap<>();
            for (String key : merge.oldKeys()) {
                if (json.has(key)) {
                    old.put(key, json.remove(key));
                }
            }
            if (old.isEmpty()) {
                continue;
            }
            if (json.has(merge.newKey())) {
                notes.add(new Note(
                        false,
                        "Config: removed " + String.join(", ", old.keySet()) + "; " + merge.newKey()
                                + " is already set"));
                continue;
            }
            Boolean agreed = agreedValue(old.values());
            if (agreed != null) {
                json.add(merge.newKey(), new JsonPrimitive(agreed));
                notes.add(new Note(
                        false,
                        "Config: merged " + String.join(", ", old.keySet()) + " into " + merge.newKey() + " = "
                                + agreed));
            } else {
                json.add(merge.newKey(), new JsonPrimitive(merge.defaultValue()));
                notes.add(new Note(
                        true,
                        "Config: " + describe(old) + " disagree; " + merge.newKey() + " set to its default "
                                + merge.defaultValue() + ". Change it with /ft or in config.json."));
            }
        }
        for (Map.Entry<String, String> dropped : DROPPED) {
            if (json.has(dropped.getKey())) {
                JsonElement value = json.remove(dropped.getKey());
                notes.add(new Note(
                        false, "Config: removed " + dropped.getKey() + " (was " + value + "); " + dropped.getValue()));
            }
        }
        return notes;
    }

    /** The shared boolean value, or null when the values differ or one is not a boolean. */
    private static Boolean agreedValue(Iterable<JsonElement> values) {
        Boolean shared = null;
        for (JsonElement value : values) {
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
                return null;
            }
            boolean current = value.getAsBoolean();
            if (shared == null) {
                shared = current;
            } else if (shared != current) {
                return null;
            }
        }
        return shared;
    }

    private static String describe(Map<String, JsonElement> old) {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : old.entrySet()) {
            parts.add(entry.getKey() + "=" + entry.getValue());
        }
        return String.join(", ", parts);
    }
}
