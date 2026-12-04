package com.xytronix.forgottentemple.phasing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PhasedEventsDecisionTest {
    private static final UUID ALICE = UUID.randomUUID();
    private static final UUID BOB = UUID.randomUUID();

    @Test
    void firstPowerOnTheServerStartsTheGlobalEventEvenNextToARunningEvent() {
        assertEquals(PhasedEvents.Start.FIRST, PhasedEvents.decide(0, 10, 512));
    }

    @Test
    void laterPowerStartsACopyOnlyOutsideTheExclusionRadius() {
        assertEquals(PhasedEvents.Start.EXCLUDED, PhasedEvents.decide(1, 511.0 * 511, 512));
        assertEquals(PhasedEvents.Start.COPY, PhasedEvents.decide(1, 512.0 * 512, 512));
        assertEquals(PhasedEvents.Start.COPY, PhasedEvents.decide(1, -1, 512));
        assertEquals(PhasedEvents.Start.COPY, PhasedEvents.decide(1, 0, 0));
    }

    @Test
    void perpetualPickIsAmongPoweredPlayersOrVanillaWhenNone() {
        Map<UUID, Integer> power = Map.of(ALICE, 1);
        assertEquals(Set.of(ALICE), PhasedEvents.powered(List.of(ALICE, BOB), p -> power.getOrDefault(p, 0)));
        assertNull(PhasedEvents.powered(List.of(BOB), p -> power.getOrDefault(p, 0)));
    }
}
