package com.xytronix.forgottentemple.npc;

import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.modules.entity.component.Invulnerable;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.role.Role;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.logging.Level;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public final class TempleNpcProtection {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();

    enum Invulnerability {
        KEEP,
        REMOVE,
        RESTORE
    }

    private final TempleNpcs npcs;
    private final BooleanSupplier npcDamageable;
    private final Predicate<TempleNpcGroup> groupProtected;
    private volatile boolean disabled;

    public TempleNpcProtection(
            @Nonnull TempleNpcs npcs,
            @Nonnull BooleanSupplier npcDamageable,
            @Nonnull Predicate<TempleNpcGroup> groupProtected) {
        this.npcs = npcs;
        this.npcDamageable = npcDamageable;
        this.groupProtected = groupProtected;
    }

    static boolean cancelsDamage(
            boolean npcDamageable, @Nullable TempleNpcGroup group, @Nonnull Predicate<TempleNpcGroup> groupProtected) {
        return !npcDamageable || (group != null && groupProtected.test(group));
    }

    static Invulnerability invulnerability(
            @Nullable TempleNpcGroup group,
            boolean roleInvulnerable,
            @Nonnull Predicate<TempleNpcGroup> groupProtected) {
        if (group == null) {
            return Invulnerability.KEEP;
        }
        if (group == TempleNpcGroup.HOSTILES) {
            return roleInvulnerable ? Invulnerability.RESTORE : Invulnerability.KEEP;
        }
        if (!groupProtected.test(group)) {
            return Invulnerability.REMOVE;
        }
        return roleInvulnerable ? Invulnerability.RESTORE : Invulnerability.KEEP;
    }

    public boolean blocksAllDamage() {
        return !npcDamageable.getAsBoolean();
    }

    public TempleNpcs npcs() {
        return npcs;
    }

    public boolean cancelsDamage(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref) {
        if (blocksAllDamage()) {
            return true;
        }
        Role role = npcs.role(store, ref);
        return role != null && cancelsDamage(true, npcs.group(role), groupProtected);
    }

    public void apply(
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        if (disabled) {
            return;
        }
        try {
            Role role = npcs.role(store, ref);
            if (role == null) {
                return;
            }
            switch (invulnerability(npcs.group(role), role.isInvulnerable(), groupProtected)) {
                case REMOVE -> commandBuffer.tryRemoveComponent(ref, Invulnerable.getComponentType());
                case RESTORE -> commandBuffer.ensureComponent(ref, Invulnerable.getComponentType());
                case KEEP -> {}
            }
        } catch (LinkageError failure) {
            disabled = true;
            LOGGER.at(Level.WARNING).withCause(failure).log(
                    "Temple NPC invulnerability toggles disabled: this server's NPC API is not supported");
        }
    }

    public void applyAll(@Nonnull World world) {
        Store<EntityStore> store = world.getEntityStore().getStore();
        store.forEachChunk(npcs.componentType(), (chunk, commandBuffer) -> {
            for (int i = 0, size = chunk.size(); i < size; i++) {
                apply(store, chunk.getReferenceTo(i), commandBuffer);
            }
        });
    }
}
