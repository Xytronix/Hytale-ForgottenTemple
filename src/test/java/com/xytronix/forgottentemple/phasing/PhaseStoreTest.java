package com.xytronix.forgottentemple.phasing;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PhaseStoreTest {
    @TempDir
    Path dir;

    private final List<String> warnings = new ArrayList<>();
    private final List<PhaseStore> opened = new ArrayList<>();

    private PhaseStore open() {
        PhaseStore store = new PhaseStore(dir.resolve("phasing.json"), warnings::add);
        opened.add(store);
        return store;
    }

    /** Finishes pending background saves before the temp dir is deleted. */
    @AfterEach
    void closeAll() {
        opened.forEach(PhaseStore::close);
    }

    @Test
    void levelsArePerPlayerAndOnlyRise() {
        PhaseStore store = open();
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        assertTrue(store.raise(alice, "goblin_breach_duration", 2));
        assertFalse(store.raise(alice, "goblin_breach_duration", 1));
        assertEquals(2, store.level(alice, "goblin_breach_duration"));
        assertEquals(0, store.level(bob, "goblin_breach_duration"));
        assertFalse(store.hasAny(bob));
        assertTrue(store.hasAny(alice));
    }

    @Test
    void survivesRestartAndResetKeepsName() {
        UUID alice = UUID.randomUUID();
        PhaseStore store = open();
        store.seen(alice, "Alice", 10);
        store.raise(alice, "goblin_lab_power", 1);
        store.close();

        PhaseStore reloaded = open();
        assertEquals(1, reloaded.level(alice, "goblin_lab_power"));
        assertEquals(alice, reloaded.resolve("alice"));
        assertTrue(reloaded.reset(alice));
        assertFalse(reloaded.reset(alice));
        reloaded.close();

        PhaseStore again = open();
        assertFalse(again.hasAny(alice));
        assertEquals("Alice", again.nameOf(alice));
    }

    @Test
    void listenersHearEveryChangeButNotNoOps() {
        PhaseStore store = open();
        UUID alice = UUID.randomUUID();
        List<UUID> heard = new ArrayList<>();
        store.addListener(heard::add);
        store.raise(alice, "goblin_lab_power", 1);
        store.raise(alice, "goblin_lab_power", 1);
        store.reset(alice);
        assertEquals(List.of(alice, alice), heard);
    }

    @Test
    void unreadableFileIsKeptAsideAndStoreStartsEmpty() throws Exception {
        Files.writeString(dir.resolve("phasing.json"), "{not json");
        PhaseStore store = open();
        assertTrue(store.playersWithProgress().isEmpty());
        assertEquals(1, warnings.size());
        try (var files = Files.list(dir)) {
            assertTrue(files.anyMatch(p -> p.getFileName().toString().startsWith("phasing.json.unreadable-")));
        }
    }

    @Test
    void resolvePrefersMostRecentlySeenName() {
        PhaseStore store = open();
        UUID older = UUID.randomUUID();
        UUID newer = UUID.randomUUID();
        store.seen(older, "Sam", 1);
        store.seen(newer, "sam", 2);
        assertEquals(newer, store.resolve("SAM"));
        assertEquals(older, store.resolve(older.toString()));
        assertNull(store.resolve("nobody"));
    }

    @Test
    void latestSeenOfTheSameNameIsSavedWithoutRename() throws Exception {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        PhaseStore store = open();
        store.seen(first, "Sam", 1);
        store.seen(second, "Sam", 2);
        // first comes back later under the same name: no rename, but the newer activity must reach the file without
        // a clean shutdown (a crash keeps only what the background save wrote)
        Path file = dir.resolve("phasing.json");
        awaitFileContains(file, "\"lastSeen\": 2");
        store.seen(first, "Sam", 3);
        awaitFileContains(file, "\"lastSeen\": 3");
        PhaseStore copy = new PhaseStore(file, warnings::add);
        assertEquals(first, copy.resolve("sam"));
    }

    private static void awaitFileContains(Path file, String text) throws Exception {
        long deadline = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < deadline && !(Files.exists(file) && Files.readString(file).contains(text))) {
            Thread.sleep(20);
        }
    }

    @Test
    void badRecordsAreSkippedAndTheRestLoads() throws Exception {
        UUID alice = UUID.randomUUID();
        Files.writeString(
                dir.resolve("phasing.json"),
                "{\"" + alice + "\": {\"name\": \"Alice\", \"levels\": {\"goblin_lab_power\": 1}},"
                        + " \"not-a-uuid\": {\"levels\": {}}, \"" + UUID.randomUUID() + "\": null}");
        PhaseStore store = open();
        assertEquals(1, store.level(alice, "goblin_lab_power"));
        assertEquals(1, warnings.size());
    }
}
