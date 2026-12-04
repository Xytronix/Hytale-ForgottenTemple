package com.xytronix.forgottentemple.phasing;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class UseConfirmTest {
    private final UseConfirm confirm = new UseConfirm();
    private final UUID alice = UUID.randomUUID();
    private final String generator = UseConfirm.target(4971, 163, 5033, "goblin_lab_power", 0);

    @Test
    void firstUseOnlyShowsTheCostSecondUsePays() {
        assertFalse(confirm.confirm(alice, generator, 0));
        assertTrue(confirm.confirm(alice, generator, 1000));
        // paid: the next Use shows the cost of the next level again
        assertFalse(confirm.confirm(alice, generator, 2000));
    }

    @Test
    void anotherStationLevelOrLateUseShowsTheCostAgain() {
        assertFalse(confirm.confirm(alice, generator, 0));
        assertFalse(confirm.confirm(alice, UseConfirm.target(4985, 161, 5041, "goblin_lab_teleporter", 0), 100));
        assertFalse(confirm.confirm(alice, generator, 200));
        assertFalse(confirm.confirm(alice, generator, 200 + UseConfirm.WINDOW_MS + 1));
        assertFalse(confirm.confirm(UUID.randomUUID(), generator, 300));
    }

    @Test
    void forgetDropsThePreview() {
        assertFalse(confirm.confirm(alice, generator, 0));
        confirm.forget(alice);
        assertFalse(confirm.confirm(alice, generator, 10));
    }
}
