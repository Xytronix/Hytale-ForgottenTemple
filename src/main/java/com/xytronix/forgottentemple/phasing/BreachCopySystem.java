package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.builtin.adventure.worldevents.condition.EventCondition;
import com.hypixel.hytale.builtin.adventure.worldevents.condition.LocationCondition;
import com.hypixel.hytale.builtin.adventure.worldevents.event.Fork;
import com.hypixel.hytale.builtin.adventure.worldevents.event.Stage;
import com.hypixel.hytale.builtin.adventure.worldevents.event.WorldEvent;
import com.hypixel.hytale.builtin.adventure.worldevents.system.WorldEventInitSystem;
import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.dependency.Dependency;
import com.hypixel.hytale.component.dependency.Order;
import com.hypixel.hytale.component.dependency.SystemDependency;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.RefSystem;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.lang.reflect.Field;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Per-player breach copies across restarts (review 2 N4). A copy is a persistent world event, so Hytale saves it in
 * {@code WorldEventStorage} and, on load, {@code WorldEventInitSystem} rebuilds its stage tree from the asset and
 * resumes it at the saved stage (release/pre identical). That rebuild knows nothing of the copy's owner, so this system
 * runs right after it: on LOAD it gives every FT player location in the rebuilt tree the owner saved for the event; on
 * REMOVE (the event ended or was stopped) it forgets the owner. Without a saved owner (record lost) the location keeps
 * the vanilla rule of the first breach (owner of the global first breach, else a powered player), so the copy still
 * places and ends, and rolls back what it pasted.
 */
final class BreachCopySystem extends RefSystem<EntityStore> {
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    /** {@code LocationCondition.location} (protected, same name and type on 0.7.7 and 0.8.0-pre). */
    @Nullable
    private static final Field LOCATION = locationField();

    private final BreachCopyOwners owners;

    BreachCopySystem(@Nonnull BreachCopyOwners owners) {
        this.owners = owners;
    }

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        return WorldEvent.getComponentType();
    }

    @Nonnull
    @Override
    public Set<Dependency<EntityStore>> getDependencies() {
        return Set.of(new SystemDependency<>(Order.AFTER, WorldEventInitSystem.class));
    }

    @Override
    public void onEntityAdded(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull AddReason reason,
            @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        if (reason != AddReason.LOAD) {
            return;
        }
        WorldEvent event = store.getComponent(ref, WorldEvent.getComponentType());
        if (event == null || !PhasedEvents.COPY_EVENT.equals(event.asset)) {
            return;
        }
        UUID owner = owners.owner(event.uuid);
        if (owner == null) {
            LOGGER.at(Level.WARNING).log(
                    "Phasing: breach copy %s has no saved owner; it is placed like the first breach", event.uuid);
            return;
        }
        int bound = bindOwner(event, owner);
        LOGGER.at(Level.INFO).log(
                "Phasing: resumed breach copy %s of %s at stage %d (%d locations)",
                event.uuid, owner, event.stage.id(), bound);
    }

    @Override
    public void onEntityRemove(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull RemoveReason reason,
            @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        if (reason != RemoveReason.REMOVE) {
            return;
        }
        WorldEvent event = commandBuffer.getComponent(ref, WorldEvent.getComponentType());
        if (event != null && PhasedEvents.COPY_EVENT.equals(event.asset)) {
            owners.remove(event.uuid);
        }
    }

    /** Gives every FT owner-mode location in the event's stage tree its owner; returns how many. */
    static int bindOwner(@Nonnull WorldEvent event, @Nonnull UUID owner) {
        Field field = LOCATION;
        if (field == null) {
            return 0;
        }
        int[] bound = {0};
        Stage.walk(event.root, bound, (stage, count) -> {
            for (Fork fork : stage.forks()) {
                for (EventCondition condition : fork.conditions()) {
                    if (condition instanceof LocationCondition location
                            && locationOf(field, location) instanceof EventPlayerLocation player
                            && player.bindOwner(owner)) {
                        count[0]++;
                    }
                }
            }
            return null;
        });
        return bound[0];
    }

    @Nullable
    private static Object locationOf(@Nonnull Field field, @Nonnull LocationCondition condition) {
        try {
            return field.get(condition);
        } catch (IllegalAccessException failure) {
            return null;
        }
    }

    @Nullable
    private static Field locationField() {
        try {
            Field field = LocationCondition.class.getDeclaredField("location");
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException | RuntimeException failure) {
            LOGGER.at(Level.WARNING).log(
                    "Phasing: this server's LocationCondition has no 'location' field; resumed breach copies are"
                            + " placed like the first breach");
            return null;
        }
    }
}
