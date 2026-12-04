package com.xytronix.forgottentemple.interaction;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hypixel.hytale.logger.HytaleLogger;
import com.xytronix.forgottentemple.protection.TempleProtectionManager;
import org.junit.jupiter.api.Test;

class TempleRejoinGuardTest {
    private final TempleRejoinGuard guard = new TempleRejoinGuard(
            "ForgottenTemple",
            new TempleProtectionManager(),
            (world, player, current) -> TempleRejoinGuard.fragmentPortal(),
            HytaleLogger.forEnclosingClass());

    @Test
    void chunkLocalFragmentReturnPointIsStranded() {
        assertTrue(guard.isStranded(true, 15.5, 30.5));
    }

    @Test
    void returnToTheFragmentPortalIsKept() {
        assertFalse(guard.isStranded(true, 4975.5, 5054.5));
    }

    @Test
    void playersSavedInTheTempleAreNeverMoved() {
        assertFalse(guard.isStranded(false, 15.5, 30.5));
    }
}
