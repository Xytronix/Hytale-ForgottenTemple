package com.xytronix.forgottentemple.phasing;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BarterStockTest {
    @TempDir
    Path dir;

    private static final String SHOP = "Kweebec_Merchant";
    private final AtomicLong seeds = new AtomicLong(100);

    /** Day {@code day} after the game epoch at {@code hour}:00. */
    private static Instant at(long day, int hour) {
        return BarterStock.ZERO_YEAR.plus(Duration.ofDays(day)).plus(Duration.ofHours(hour));
    }

    private BarterStock.Entry current(BarterStock stock, UUID player, Instant now) {
        return stock.current(
                player, SHOP, now, 3, 6, seed -> new int[] {10, (int) (seed % 7) + 1}, seeds::incrementAndGet);
    }

    @Test
    void restockScheduleMatchesVanilla() {
        // Interval 3 days, hour 6: day 3 before 06:00 restocks the same day; after it, on day 6.
        assertEquals(at(3, 6), BarterStock.nextRestock(at(3, 5), 3, 6));
        assertEquals(at(6, 6), BarterStock.nextRestock(at(3, 6), 3, 6));
        assertEquals(at(6, 6), BarterStock.nextRestock(at(4, 23), 3, 6));
    }

    @Test
    void stockIsPerPlayerAndRestocksOnSchedule() {
        BarterStock stock = new BarterStock(dir.resolve("merchant_stock.json"), w -> fail(w));
        try {
            UUID alice = UUID.randomUUID();
            UUID bob = UUID.randomUUID();
            assertEquals(10, current(stock, alice, at(4, 0)).stock[0]);
            assertTrue(stock.take(alice, SHOP, 0, 10));
            assertFalse(stock.take(alice, SHOP, 0, 1));
            assertEquals(0, current(stock, alice, at(5, 0)).stock[0]);
            assertEquals(10, current(stock, bob, at(5, 0)).stock[0]);
            BarterStock.Entry restocked = current(stock, alice, at(6, 6));
            assertEquals(10, restocked.stock[0]);
            assertEquals(at(9, 6), restocked.nextRefresh);
        } finally {
            stock.close();
        }
    }

    @Test
    void stockAndSeedSurviveARestart() {
        UUID alice = UUID.randomUUID();
        BarterStock first = new BarterStock(dir.resolve("merchant_stock.json"), w -> fail(w));
        long seed = current(first, alice, at(4, 0)).seed;
        assertTrue(first.take(alice, SHOP, 1, 1));
        int left = current(first, alice, at(4, 1)).stock[1];
        first.close();

        BarterStock second = new BarterStock(dir.resolve("merchant_stock.json"), w -> fail(w));
        try {
            BarterStock.Entry loaded = current(second, alice, at(4, 2));
            assertEquals(seed, loaded.seed);
            assertEquals(left, loaded.stock[1]);
            assertEquals(at(6, 6), loaded.nextRefresh);
        } finally {
            second.close();
        }
    }
}
