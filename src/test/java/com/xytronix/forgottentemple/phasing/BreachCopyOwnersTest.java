package com.xytronix.forgottentemple.phasing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BreachCopyOwnersTest {
    @TempDir
    Path dir;

    private final List<String> warnings = new ArrayList<>();

    @Test
    void ownersSurviveRestartAndEndedCopiesAreForgotten() {
        Path file = dir.resolve("phasing-breach-copies.txt");
        UUID copyA = UUID.randomUUID();
        UUID copyB = UUID.randomUUID();
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        BreachCopyOwners owners = new BreachCopyOwners(file, warnings::add);
        owners.put(copyA, alice);
        owners.put(copyB, bob);

        BreachCopyOwners restarted = new BreachCopyOwners(file, warnings::add);
        assertEquals(alice, restarted.owner(copyA));
        assertEquals(bob, restarted.owner(copyB));

        restarted.remove(copyA);
        restarted.remove(copyB);
        assertFalse(Files.exists(file));
        assertNull(new BreachCopyOwners(file, warnings::add).owner(copyA));
        assertTrue(warnings.isEmpty());
    }

    @Test
    void unreadableLinesAreSkipped() throws Exception {
        Path file = dir.resolve("phasing-breach-copies.txt");
        UUID copy = UUID.randomUUID();
        UUID alice = UUID.randomUUID();
        Files.writeString(file, "garbage\n" + copy + " " + alice + "\nnot-a-uuid x\n");
        BreachCopyOwners owners = new BreachCopyOwners(file, warnings::add);
        assertEquals(alice, owners.owner(copy));
        assertEquals(1, owners.size());
        assertEquals(2, warnings.size());
    }

    /** The resumed copy finds its owner through LocationCondition.location; the field must exist on this server. */
    @Test
    void locationConditionKeepsItsLocationField() throws Exception {
        var field = com.hypixel.hytale.builtin.adventure.worldevents.condition.LocationCondition.class
                .getDeclaredField("location");
        assertEquals(
                com.hypixel.hytale.builtin.adventure.worldevents.condition.location.EventLocation.class,
                field.getType());
    }
}
