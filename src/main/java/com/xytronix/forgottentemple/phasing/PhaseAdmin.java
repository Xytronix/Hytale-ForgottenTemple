package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.event.EventPriority;
import com.hypixel.hytale.server.core.NameMatching;
import com.hypixel.hytale.server.core.event.events.player.PlayerConnectEvent;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.xytronix.forgottentemple.lab.TempleLabState;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public final class PhaseAdmin {
    private PhaseAdmin() {}

    static void register(@Nonnull JavaPlugin plugin) {
        plugin.getEventRegistry()
                .registerAsyncGlobal(
                        EventPriority.LATE,
                        PlayerConnectEvent.class,
                        future -> future.thenApply(event -> {
                            if (Phasing.isEnabled()) {
                                PlayerRef ref = event.getPlayerRef();
                                Phasing.store().seen(ref.getUuid(), ref.getUsername(), System.currentTimeMillis());
                            }
                            return event;
                        }));
    }

    public record Request(@Nonnull Kind kind, @Nullable String arg) {
        public enum Kind {
            RESET,
            STATUS,
            USAGE
        }
    }

    @Nonnull
    public static Request parse(@Nonnull String[] words) {
        if (words.length == 0) {
            return new Request(Request.Kind.USAGE, null);
        }
        return switch (words[0].toLowerCase(java.util.Locale.ROOT)) {
            case "reset" ->
                words.length == 2 ? new Request(Request.Kind.RESET, words[1]) : new Request(Request.Kind.USAGE, null);
            case "status" ->
                words.length <= 2
                        ? new Request(Request.Kind.STATUS, words.length == 2 ? words[1] : null)
                        : new Request(Request.Kind.USAGE, null);
            default -> new Request(Request.Kind.USAGE, null);
        };
    }

    @Nullable
    static UUID resolve(@Nonnull String nameOrUuid, @Nonnull Function<String, UUID> online, @Nonnull PhaseStore store) {
        UUID found = online.apply(nameOrUuid);
        return found != null ? found : store.resolve(nameOrUuid);
    }

    @Nonnull
    static String describe(@Nonnull Map<String, Integer> levels) {
        if (levels.isEmpty()) {
            return "no Goblin Lab progress";
        }
        StringBuilder out = new StringBuilder();
        levels.forEach((key, level) -> {
            if (out.length() > 0) {
                out.append(", ");
            }
            out.append(key).append('=').append(level);
        });
        return out.toString();
    }

    @Nullable
    private static UUID onlineByName(@Nonnull String name) {
        PlayerRef ref = Universe.get().getPlayerByUsername(name, NameMatching.EXACT_IGNORE_CASE);
        return ref == null ? null : ref.getUuid();
    }

    @Nonnull
    private static String label(@Nonnull UUID player) {
        String name = Phasing.store().nameOf(player);
        PlayerRef online = Universe.get().getPlayer(player);
        if (online != null) {
            name = online.getUsername();
        }
        return (name == null ? "?" : name) + " (" + player + ")";
    }

    @Nonnull
    public static String reset(@Nonnull String nameOrUuid) {
        PhaseStore store = Phasing.store();
        UUID player = resolve(nameOrUuid, PhaseAdmin::onlineByName, store);
        if (player == null) {
            return "Unknown player '" + nameOrUuid + "' (not online and never seen by Forgotten Temple).";
        }
        boolean had = store.reset(player);
        PlayerRef online = Universe.get().getPlayer(player);
        if (online != null && isInTemple(online)) {
            PhasingView.refresh(online);
        }
        return had
                ? "Reset the Goblin Lab progress of " + label(player) + "."
                : label(player) + " had no Goblin Lab progress.";
    }

    @Nonnull
    public static List<String> status(@Nullable String nameOrUuid) {
        PhaseStore store = Phasing.store();
        List<String> out = new ArrayList<>();
        if (nameOrUuid != null) {
            UUID player = resolve(nameOrUuid, PhaseAdmin::onlineByName, store);
            if (player == null) {
                out.add("Unknown player '" + nameOrUuid + "' (not online and never seen by Forgotten Temple).");
            } else {
                out.add(label(player) + ": " + describe(store.levels(player)));
            }
            return out;
        }
        List<UUID> players = store.playersWithProgress();
        out.add("Phasing is " + (Phasing.isEnabled() ? "on" : "off") + "; " + players.size()
                + " player(s) with Goblin Lab progress.");
        for (UUID player : players) {
            out.add(label(player) + ": " + describe(store.levels(player)));
        }
        return out;
    }

    private static boolean isInTemple(@Nonnull PlayerRef player) {
        UUID worldId = player.getWorldUuid();
        World world = worldId == null ? null : Universe.get().getWorld(worldId);
        return TempleLabState.isTempleWorld(world);
    }
}
