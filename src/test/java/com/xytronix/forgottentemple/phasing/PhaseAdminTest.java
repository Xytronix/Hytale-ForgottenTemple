package com.xytronix.forgottentemple.phasing;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PhaseAdminTest {
    @TempDir
    Path dir;

    @Test
    void onlyResetAndStatusAreAdminRequests() {
        assertEquals(
                PhaseAdmin.Request.Kind.USAGE, PhaseAdmin.parse(new String[0]).kind());
        assertEquals(
                PhaseAdmin.Request.Kind.USAGE,
                PhaseAdmin.parse(new String[] {"on"}).kind());
    }

    @Test
    void resetNeedsExactlyOnePlayerAndStatusAtMostOne() {
        PhaseAdmin.Request reset = PhaseAdmin.parse(new String[] {"RESET", "Alice"});
        assertEquals(PhaseAdmin.Request.Kind.RESET, reset.kind());
        assertEquals("Alice", reset.arg());
        assertEquals(
                PhaseAdmin.Request.Kind.USAGE,
                PhaseAdmin.parse(new String[] {"reset"}).kind());
        assertEquals(
                PhaseAdmin.Request.Kind.USAGE,
                PhaseAdmin.parse(new String[] {"reset", "a", "b"}).kind());
        assertNull(PhaseAdmin.parse(new String[] {"status"}).arg());
        assertEquals("Bob", PhaseAdmin.parse(new String[] {"status", "Bob"}).arg());
    }

    @Test
    void onlinePlayerWinsOverAnOfflineNameAndOfflineNamesResolveFromTheStore() {
        PhaseStore store = new PhaseStore(dir.resolve("phasing.json"), w -> {});
        try {
            UUID offlineBob = UUID.randomUUID();
            UUID onlineBob = UUID.randomUUID();
            store.seen(offlineBob, "Bob", 1);
            assertEquals(offlineBob, PhaseAdmin.resolve("bob", name -> null, store));
            assertEquals(onlineBob, PhaseAdmin.resolve("bob", name -> onlineBob, store));
            assertNull(PhaseAdmin.resolve("Carol", name -> null, store));
        } finally {
            store.close();
        }
    }
}
