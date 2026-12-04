package com.xytronix.forgottentemple.phasing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class BreachTimeTest {
    @Test
    void addsTheOpenersBonusWhenTheUniverseFlagGaveNothing() {
        assertEquals(240, BreachTime.secondsToAdd(240, 0));
        assertEquals(0, BreachTime.secondsToAdd(0, 0));
    }

    @Test
    void neverDoublesWhatTheUniverseFlagAlreadyGave() {
        assertEquals(120, BreachTime.secondsToAdd(240, 120));
        assertEquals(0, BreachTime.secondsToAdd(180, 180));
    }

    @Test
    void neverShortensABreach() {
        assertEquals(0, BreachTime.secondsToAdd(120, 240));
        assertEquals(0, BreachTime.secondsToAdd(0, 180));
    }

    @Test
    void summonsMatchTheOldestFromTheSameWorldAndExpire() {
        UUID temple = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        BreachTime.Summons summons = new BreachTime.Summons();
        summons.add(new BreachTime.Summon(bob, other, 0));
        summons.add(new BreachTime.Summon(alice, temple, 10));
        assertEquals(alice, summons.take(temple, 20));
        assertNull(summons.take(temple, 20));
        assertNull(summons.take(other, BreachTime.SUMMON_MATCH_NANOS + 1));
        assertEquals(0, summons.size());
    }

    @Test
    void aRepeatedConfirmationKeepsOneSummonPerPlayer() {
        UUID temple = UUID.randomUUID();
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        BreachTime.Summons summons = new BreachTime.Summons();
        summons.add(new BreachTime.Summon(alice, temple, 0));
        summons.add(new BreachTime.Summon(alice, temple, 1));
        assertEquals(alice, summons.take(temple, 2));
        summons.add(new BreachTime.Summon(bob, temple, 3));
        assertEquals(bob, summons.take(temple, 4));
    }

    @Test
    void aDisconnectDropsThePlayersPendingSummon() {
        UUID temple = UUID.randomUUID();
        UUID alice = UUID.randomUUID();
        BreachTime.Summons summons = new BreachTime.Summons();
        summons.add(new BreachTime.Summon(alice, temple, 0));
        summons.forget(alice);
        assertNull(summons.take(temple, 1));
    }
}
