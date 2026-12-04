package com.xytronix.forgottentemple;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class FrozenClockTest {
    @Test
    void laterTimeTodayStaysOnTheSameDay() {
        assertEquals(
                Instant.parse("0001-01-05T12:00:00Z"),
                ForgottenTempleMod.frozenClockTarget(Instant.parse("0001-01-05T03:00:00Z"), LocalTime.of(12, 0)));
    }

    @Test
    void earlierTimeMovesToTheNextDayLikeVanillaTime() {
        assertEquals(
                Instant.parse("0001-01-06T03:00:00Z"),
                ForgottenTempleMod.frozenClockTarget(Instant.parse("0001-01-05T18:00:00Z"), LocalTime.of(3, 0)));
    }

    @Test
    void sameTimeKeepsTheClock() {
        Instant now = Instant.parse("0001-01-05T03:00:00Z");
        assertEquals(now, ForgottenTempleMod.frozenClockTarget(now, LocalTime.of(3, 0)));
    }
}
