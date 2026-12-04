package com.xytronix.forgottentemple.phasing;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Per-player barter stock for {@code PerPlayerMerchantStock}: one stock array, restock time and trade-pool seed per
 * player and shop, with the vanilla restock schedule ({@code BarterShopState.checkRefresh} /
 * {@code calculateNextScheduledRestock}). Plain Java (no server types), saved to {@code merchant_stock.json} on a
 * background thread.
 */
final class BarterStock {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Vanilla {@code WorldTimeResource.ZERO_YEAR}: the game calendar epoch the restock days count from. */
    static final Instant ZERO_YEAR = Instant.parse("0001-01-01T00:00:00Z");

    /** One player's state of one shop. {@code nextRefresh} is null when the shop never restocks. */
    static final class Entry {
        int[] stock = new int[0];
        Instant nextRefresh;
        long seed;
    }

    private final Path file;
    private final Consumer<String> warn;
    private final Map<UUID, Map<String, Entry>> players = new ConcurrentHashMap<>();
    private final ExecutorService saver = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ForgottenTemple-merchant-save");
        t.setDaemon(true);
        return t;
    });
    private final AtomicBoolean savePending = new AtomicBoolean();
    private final Object fileLock = new Object();

    BarterStock(@Nonnull Path file, @Nonnull Consumer<String> warn) {
        this.file = file;
        this.warn = warn;
        load();
    }

    /**
     * The player's current state of the shop: created full on first use, restocked (fresh seed, full stock) once
     * {@code now} reaches the scheduled restock, grown when the shop gained trades. Returns a copy.
     *
     * @param intervalDays the shop's RefreshInterval days, 0 when it has none (never restocks)
     * @param maxStock the full stock per trade for a trade-pool seed
     */
    synchronized Entry current(
            @Nonnull UUID player,
            @Nonnull String shop,
            @Nonnull Instant now,
            int intervalDays,
            int restockHour,
            @Nonnull LongFunction<int[]> maxStock,
            @Nonnull LongSupplier newSeed) {
        Map<String, Entry> shops = players.computeIfAbsent(player, k -> new ConcurrentHashMap<>());
        Entry entry = shops.get(shop);
        boolean changed = false;
        if (entry == null) {
            entry = new Entry();
            restock(entry, maxStock, newSeed);
            entry.nextRefresh = intervalDays > 0 ? nextRestock(now, intervalDays, restockHour) : null;
            shops.put(shop, entry);
            changed = true;
        } else if (intervalDays > 0) {
            if (entry.nextRefresh == null) {
                entry.nextRefresh = nextRestock(now, intervalDays, restockHour);
                changed = true;
            } else if (!now.isBefore(entry.nextRefresh)) {
                restock(entry, maxStock, newSeed);
                entry.nextRefresh = nextRestock(now, intervalDays, restockHour);
                changed = true;
            }
        }
        int[] full = maxStock.apply(entry.seed);
        if (entry.stock.length < full.length) {
            int[] grown = new int[full.length];
            System.arraycopy(entry.stock, 0, grown, 0, entry.stock.length);
            System.arraycopy(full, entry.stock.length, grown, entry.stock.length, full.length - entry.stock.length);
            entry.stock = grown;
            changed = true;
        }
        if (changed) {
            scheduleSave();
        }
        return copy(entry);
    }

    /** Takes {@code quantity} of trade {@code index} from the player's stock. False when not enough is left. */
    synchronized boolean take(@Nonnull UUID player, @Nonnull String shop, int index, int quantity) {
        Map<String, Entry> shops = players.get(player);
        Entry entry = shops == null ? null : shops.get(shop);
        if (entry == null
                || index < 0
                || index >= entry.stock.length
                || quantity <= 0
                || entry.stock[index] < quantity) {
            return false;
        }
        entry.stock[index] -= quantity;
        scheduleSave();
        return true;
    }

    /** Undoes a {@link #take} whose payment failed. */
    synchronized void giveBack(@Nonnull UUID player, @Nonnull String shop, int index, int quantity) {
        Map<String, Entry> shops = players.get(player);
        Entry entry = shops == null ? null : shops.get(shop);
        if (entry != null && index >= 0 && index < entry.stock.length && quantity > 0) {
            entry.stock[index] += quantity;
            scheduleSave();
        }
    }

    /** Vanilla {@code BarterShopState.calculateNextScheduledRestock} (b258/b297 BarterShopState.java:380-405). */
    @Nonnull
    static Instant nextRestock(@Nonnull Instant now, int intervalDays, int restockHour) {
        LocalDateTime dateTime = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        long daysSinceEpoch = Duration.between(ZERO_YEAR, now).toDays();
        long nextDay = (daysSinceEpoch / intervalDays + 1) * intervalDays;
        if (daysSinceEpoch % intervalDays == 0 && dateTime.getHour() < restockHour) {
            nextDay = daysSinceEpoch;
        }
        return ZERO_YEAR.plus(Duration.ofDays(nextDay)).plus(Duration.ofHours(restockHour));
    }

    private static void restock(Entry entry, LongFunction<int[]> maxStock, LongSupplier newSeed) {
        entry.seed = newSeed.getAsLong();
        entry.stock = maxStock.apply(entry.seed).clone();
    }

    private static Entry copy(Entry entry) {
        Entry out = new Entry();
        out.stock = entry.stock.clone();
        out.nextRefresh = entry.nextRefresh;
        out.seed = entry.seed;
        return out;
    }

    /** Stored shape: epoch seconds instead of Instant (Gson has no Instant adapter). */
    private static final class Stored {
        int[] stock;
        Long nextRefresh;
        long seed;
    }

    private void scheduleSave() {
        if (savePending.compareAndSet(false, true)) {
            try {
                saver.execute(() -> {
                    savePending.set(false);
                    write();
                });
            } catch (RejectedExecutionException closed) {
                savePending.set(false);
                write();
            }
        }
    }

    /** Writes any pending change and stops the save thread. */
    void close() {
        saver.shutdown();
        try {
            if (!saver.awaitTermination(10, TimeUnit.SECONDS)) {
                warn.accept("Merchant stock: save thread did not finish in 10 s");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        write();
    }

    private void load() {
        if (!Files.exists(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file)) {
            Map<String, Map<String, Stored>> stored =
                    GSON.fromJson(reader, new TypeToken<Map<String, Map<String, Stored>>>() {}.getType());
            if (stored == null) {
                return;
            }
            stored.forEach((uuid, shops) -> {
                Map<String, Entry> out = new ConcurrentHashMap<>();
                if (shops != null) {
                    shops.forEach((shop, s) -> {
                        if (shop != null && s != null && s.stock != null) {
                            Entry e = new Entry();
                            e.stock = s.stock;
                            e.nextRefresh = s.nextRefresh == null ? null : Instant.ofEpochSecond(s.nextRefresh);
                            e.seed = s.seed;
                            out.put(shop, e);
                        }
                    });
                }
                players.put(UUID.fromString(uuid), out);
            });
        } catch (IOException | JsonParseException | IllegalArgumentException e) {
            Path aside = file.resolveSibling(file.getFileName() + ".unreadable-" + System.currentTimeMillis());
            try {
                Files.copy(file, aside, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
                // The warning below still names the original file.
            }
            warn.accept("Merchant stock: could not read " + file + " (" + e.getMessage() + "), copied it to " + aside
                    + " and started empty");
        }
    }

    /**
     * Saves a snapshot. The file lock keeps writes in order (a later snapshot is never overwritten by an earlier one);
     * the stock monitor is held only while copying, so a trade on the world thread never waits for the disk.
     */
    private void write() {
        synchronized (fileLock) {
            writeLocked(snapshot());
        }
    }

    @Nonnull
    private synchronized Map<String, Map<String, Stored>> snapshot() {
        Map<String, Map<String, Stored>> out = new TreeMap<>();
        players.forEach((uuid, shops) -> {
            Map<String, Stored> s = new TreeMap<>();
            shops.forEach((shop, e) -> {
                Stored st = new Stored();
                st.stock = e.stock.clone();
                st.nextRefresh = e.nextRefresh == null ? null : e.nextRefresh.getEpochSecond();
                st.seed = e.seed;
                s.put(shop, st);
            });
            out.put(uuid.toString(), s);
        });
        return out;
    }

    private void writeLocked(@Nonnull Map<String, Map<String, Stored>> out) {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(tmp)) {
                GSON.toJson(out, writer);
            }
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            warn.accept("Merchant stock: failed to write " + file + ": " + e.getMessage());
        }
    }

    @Nullable
    Entry peek(@Nonnull UUID player, @Nonnull String shop) {
        Map<String, Entry> shops = players.get(player);
        Entry entry = shops == null ? null : shops.get(shop);
        return entry == null ? null : copy(entry);
    }
}
