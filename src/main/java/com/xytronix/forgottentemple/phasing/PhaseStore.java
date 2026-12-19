package com.xytronix.forgottentemple.phasing;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public final class PhaseStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    static final class Entry {
        String name;
        Map<String, Integer> levels = new ConcurrentHashMap<>();
        long lastSeen;
    }

    private final Path file;
    private final Consumer<String> warn;
    private final Map<UUID, Entry> players = new ConcurrentHashMap<>();
    private final List<Consumer<UUID>> listeners = new CopyOnWriteArrayList<>();
    private final ExecutorService saver = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ForgottenTemple-phasing-save");
        t.setDaemon(true);
        return t;
    });
    private final AtomicBoolean savePending = new AtomicBoolean();

    public PhaseStore(@Nonnull Path file, @Nonnull Consumer<String> warn) {
        this.file = file;
        this.warn = warn;
        load();
    }

    public int level(@Nullable UUID player, @Nonnull String key) {
        if (player == null) {
            return 0;
        }
        Entry entry = players.get(player);
        if (entry == null) {
            return 0;
        }
        Integer level = entry.levels.get(key);
        return level == null ? 0 : level;
    }

    public boolean has(@Nullable UUID player, @Nonnull String key) {
        return level(player, key) > 0;
    }

    public boolean hasAny(@Nullable UUID player) {
        if (player == null) {
            return false;
        }
        Entry entry = players.get(player);
        return entry != null && !entry.levels.isEmpty();
    }

    public boolean raise(@Nonnull UUID player, @Nonnull String key, int level) {
        if (level <= 0) {
            return false;
        }
        Entry entry = players.computeIfAbsent(player, k -> new Entry());
        int[] before = {0};
        entry.levels.compute(key, (k, old) -> {
            before[0] = old == null ? 0 : old;
            return Math.max(before[0], level);
        });
        if (before[0] >= level) {
            return false;
        }
        changed(player);
        return true;
    }

    public void seen(@Nonnull UUID player, @Nullable String name, long now) {
        Entry entry = players.computeIfAbsent(player, k -> new Entry());
        if (name != null) {
            entry.name = name;
        }
        entry.lastSeen = now;
        scheduleSave();
    }

    public boolean reset(@Nonnull UUID player) {
        Entry entry = players.get(player);
        if (entry == null || entry.levels.isEmpty()) {
            return false;
        }
        entry.levels.clear();
        changed(player);
        return true;
    }

    @Nullable
    public UUID resolve(@Nonnull String nameOrUuid) {
        try {
            return UUID.fromString(nameOrUuid.trim());
        } catch (IllegalArgumentException notUuid) {
            String wanted = nameOrUuid.trim().toLowerCase(Locale.ROOT);
            UUID found = null;
            long foundSeen = Long.MIN_VALUE;
            for (Map.Entry<UUID, Entry> e : players.entrySet()) {
                String name = e.getValue().name;
                if (name != null && name.toLowerCase(Locale.ROOT).equals(wanted) && e.getValue().lastSeen > foundSeen) {
                    found = e.getKey();
                    foundSeen = e.getValue().lastSeen;
                }
            }
            return found;
        }
    }

    @Nullable
    public String nameOf(@Nonnull UUID player) {
        Entry entry = players.get(player);
        return entry == null ? null : entry.name;
    }

    @Nonnull
    public Map<String, Integer> levels(@Nonnull UUID player) {
        Entry entry = players.get(player);
        return entry == null ? Collections.emptyMap() : new TreeMap<>(entry.levels);
    }

    @Nonnull
    public List<UUID> playersWithProgress() {
        List<UUID> out = new ArrayList<>();
        players.forEach((uuid, entry) -> {
            if (!entry.levels.isEmpty()) {
                out.add(uuid);
            }
        });
        return out;
    }

    public void addListener(@Nonnull Consumer<UUID> listener) {
        listeners.add(listener);
    }

    private void changed(UUID player) {
        scheduleSave();
        for (Consumer<UUID> listener : listeners) {
            listener.accept(player);
        }
    }

    private void scheduleSave() {
        if (savePending.compareAndSet(false, true)) {
            try {
                saver.execute(() -> {
                    savePending.set(false);
                    write();
                });
            } catch (java.util.concurrent.RejectedExecutionException closed) {
                savePending.set(false);
                write();
            }
        }
    }

    public void close() {
        saver.shutdown();
        try {
            if (!saver.awaitTermination(10, TimeUnit.SECONDS)) {
                warn.accept("Phasing: save thread did not finish in 10 s");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        write();
    }

    private void load() {
        players.clear();
        if (!Files.exists(file)) {
            return;
        }
        Map<String, Entry> stored;
        try (Reader reader = Files.newBufferedReader(file)) {
            stored = GSON.fromJson(reader, new TypeToken<Map<String, Entry>>() {}.getType());
        } catch (IOException | RuntimeException e) {
            keepAside("could not read it (" + e.getMessage() + ")");
            return;
        }
        if (stored == null) {
            return;
        }
        Map<UUID, Entry> parsed = new ConcurrentHashMap<>();
        int skipped = 0;
        for (Map.Entry<String, Entry> record : stored.entrySet()) {
            Entry copy = parse(record.getKey(), record.getValue());
            if (copy == null) {
                skipped++;
            } else {
                parsed.put(UUID.fromString(record.getKey()), copy);
            }
        }
        players.putAll(parsed);
        if (skipped > 0) {
            keepAside("skipped " + skipped + " unreadable player record(s)");
        }
    }

    @Nullable
    static Entry parse(@Nullable String uuid, @Nullable Entry entry) {
        if (uuid == null || entry == null) {
            return null;
        }
        try {
            UUID.fromString(uuid);
        } catch (IllegalArgumentException notUuid) {
            return null;
        }
        Entry copy = new Entry();
        copy.name = entry.name;
        copy.lastSeen = entry.lastSeen;
        if (entry.levels != null) {
            entry.levels.forEach((k, v) -> {
                if (k != null && v != null && v > 0) {
                    copy.levels.put(k, v);
                }
            });
        }
        return copy;
    }

    private void keepAside(String why) {
        Path aside = file.resolveSibling(file.getFileName() + ".unreadable-" + System.currentTimeMillis());
        try {
            Files.copy(file, aside, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) {
        }
        warn.accept("Phasing: " + file + ": " + why + "; copied the file to " + aside);
    }

    private synchronized void write() {
        Map<String, Entry> out = new TreeMap<>();
        players.forEach((uuid, entry) -> {
            Entry copy = new Entry();
            copy.name = entry.name;
            copy.lastSeen = entry.lastSeen;
            copy.levels = new TreeMap<>(entry.levels);
            out.put(uuid.toString(), copy);
        });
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
            warn.accept("Phasing: failed to write " + file + ": " + e.getMessage());
        }
    }
}
