package com.xytronix.forgottentemple.npc;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class TempleNpcsTest {
    @Test
    void resolvesTheNpcComponentOfThisServerJar() throws Exception {
        String expected = classExists("com.hypixel.hytale.server.npc.components.NPCComponent")
                ? "com.hypixel.hytale.server.npc.components.NPCComponent"
                : "com.hypixel.hytale.server.npc.entities.NPCEntity";
        String resolved = null;
        for (String name : TempleNpcs.NPC_CLASSES) {
            try {
                TempleNpcs.handles(name, TempleNpcs.class.getClassLoader());
                resolved = name;
                break;
            } catch (ReflectiveOperationException | LinkageError ignored) {
            }
        }
        assertEquals(expected, resolved);
    }

    @Test
    void unknownApiFailsWithTheReason() {
        var failure = assertThrows(IllegalStateException.class, () -> TempleNpcs.resolve(new ClassLoader(null) {}));
        assertEquals(TempleNpcs.NPC_CLASSES.length, failure.getSuppressed().length);
    }

    private static boolean classExists(String name) {
        try {
            Class.forName(name, false, TempleNpcsTest.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
}
