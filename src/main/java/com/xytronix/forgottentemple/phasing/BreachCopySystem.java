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

final class BreachCopySystem extends RefSystem<EntityStore> {
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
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
