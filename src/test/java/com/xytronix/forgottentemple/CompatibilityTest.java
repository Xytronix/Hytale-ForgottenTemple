package com.xytronix.forgottentemple;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import com.hypixel.hytale.common.semver.Semver;
import com.hypixel.hytale.common.semver.SemverRange;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class CompatibilityTest {
    @Test
    void packagedManifestTargetsHytale080AndPre1AndMatchesProjectVersion() throws Exception {
        try (var stream = getClass().getResourceAsStream("/manifest.json")) {
            assertNotNull(stream);
            var manifest = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            assertEquals(
                    ">=0.8.0 <0.9.0 || >=0.9.0-pre.1 <0.10.0",
                    manifest.get("ServerVersion").getAsString());
            var range = SemverRange.fromString(manifest.get("ServerVersion").getAsString());
            assertTrue(range.satisfies(Semver.fromString("0.8.0")));
            assertTrue(range.satisfies(Semver.fromString("0.8.1")));
            assertTrue(range.satisfies(Semver.fromString("0.9.0-pre.1")));
            assertTrue(range.satisfies(Semver.fromString("0.9.0")));
            assertFalse(range.satisfies(Semver.fromString("0.7.7")));
            assertFalse(range.satisfies(Semver.fromString("0.8.0-pre.8")));
            assertFalse(range.satisfies(Semver.fromString("0.10.0")));
            assertEquals(
                    System.getProperty("project.version"),
                    manifest.get("Version").getAsString());
            assertEquals(
                    ForgottenTempleMod.class.getName(), manifest.get("Main").getAsString());
            assertTrue(manifest.get("IncludesAssetPack").getAsBoolean());
        }
    }

    @Test
    void testsRunOnTheServerVersionTheBuildNames() {
        String expected = System.getProperty("hytale.test.server.version");
        assertNotNull(expected);
        assertEquals(expected, SemverRange.class.getPackage().getImplementationVersion());
    }

    @Test
    void allBundledJsonAssetsRemainValid() throws Exception {
        try (var paths = Files.walk(Path.of("src/main/resources"))) {
            var assets = paths.filter(p -> p.toString().endsWith(".json")).toList();
            assertFalse(assets.isEmpty());
            for (var path : assets) {
                try (var reader = Files.newBufferedReader(path)) {
                    assertTrue(JsonParser.parseReader(reader).isJsonObject(), path.toString());
                }
            }
        }
    }
}
