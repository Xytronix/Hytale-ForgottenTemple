package com.xytronix.forgottentemple.phasing;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

final class BreachCopyOwners {
    private final Path file;
    private final Consumer<String> warn;
    private final Map<UUID, UUID> owners = new TreeMap<>();

    BreachCopyOwners(@Nonnull Path file, @Nonnull Consumer<String> warn) {
        this.file = file;
        this.warn = warn;
        load();
    }

    synchronized void put(@Nonnull UUID event, @Nonnull UUID owner) {
        if (!owner.equals(owners.put(event, owner))) {
            write();
        }
    }

    @Nullable
    synchronized UUID owner(@Nonnull UUID event) {
        return owners.get(event);
    }

    synchronized void remove(@Nonnull UUID event) {
        if (owners.remove(event) != null) {
            write();
        }
    }

    synchronized int size() {
        return owners.size();
    }

    private void load() {
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            for (String line : Files.readAllLines(file)) {
                String[] parts = line.strip().split(" ");
                if (parts.length != 2) {
                    if (!line.isBlank()) {
                        warn.accept("Phasing: skipped unreadable line '" + line + "' of " + file);
                    }
                    continue;
                }
                try {
                    owners.put(UUID.fromString(parts[0]), UUID.fromString(parts[1]));
                } catch (IllegalArgumentException bad) {
                    warn.accept("Phasing: skipped unreadable line '" + line + "' of " + file);
                }
            }
        } catch (IOException failure) {
            warn.accept("Phasing: cannot read " + file + ": " + failure.getMessage());
        }
    }

    private void write() {
        try {
            if (owners.isEmpty()) {
                Files.deleteIfExists(file);
                return;
            }
            List<String> lines = new ArrayList<>(owners.size());
            owners.forEach((event, owner) -> lines.add(event + " " + owner));
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.write(tmp, lines);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException failure) {
            warn.accept("Phasing: cannot write " + file + ": " + failure.getMessage());
        }
    }
}
