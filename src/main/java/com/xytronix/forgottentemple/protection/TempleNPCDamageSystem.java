package com.xytronix.forgottentemple.protection;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.dependency.Dependency;
import com.hypixel.hytale.component.dependency.RootDependency;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.server.core.entity.knockback.KnockbackComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.xytronix.forgottentemple.npc.TempleNpcProtection;
import java.util.Collections;
import java.util.Set;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public class TempleNPCDamageSystem extends EntityEventSystem<EntityStore, Damage> {

    private static final Logger LOGGER = Logger.getLogger(TempleNPCDamageSystem.class.getName());

    private final TempleProtectionManager protectionManager;
    private final TempleNpcProtection protection;
    private final Supplier<Boolean> protectAtSpawnSupplier;
    private final Supplier<Boolean> debugSupplier;
    private volatile boolean disabled;

    public TempleNPCDamageSystem(
            TempleProtectionManager protectionManager,
            TempleNpcProtection protection,
            Supplier<Boolean> protectAtSpawnSupplier,
            Supplier<Boolean> debugSupplier) {
        super(Damage.class);
        this.protectionManager = protectionManager;
        this.protection = protection;
        this.protectAtSpawnSupplier = protectAtSpawnSupplier;
        this.debugSupplier = debugSupplier;
    }

    /**
     * Whole-temple NPC protection covers the spawn area too; the spawn-area switch adds protection against players for
     * NPCs standing inside the spawn area.
     */
    static boolean cancels(boolean wholeTemple, boolean protectAtSpawn, boolean byPlayer, boolean npcAtSpawn) {
        return wholeTemple || (protectAtSpawn && byPlayer && npcAtSpawn);
    }

    @Override
    public void handle(
            int index,
            @Nonnull ArchetypeChunk<EntityStore> archetypeChunk,
            @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commandBuffer,
            @Nonnull Damage event) {

        if (event.isCancelled()) {
            return;
        }

        World world = store.getExternalData().getWorld();
        if (world == null || !protectionManager.isTempleWorld(world)) {
            return;
        }

        boolean cancel;
        if (disabled) {
            cancel = protection.blocksAllDamage();
        } else {
            try {
                cancel = protection.cancelsDamage(store, archetypeChunk.getReferenceTo(index));
            } catch (LinkageError failure) {
                disabled = true;
                LOGGER.log(
                        Level.WARNING,
                        "NPC protection disabled: this server's NPC API is not supported (" + failure + ")");
                cancel = protection.blocksAllDamage();
            }
        }
        if (!cancel && protectAtSpawnSupplier.get()) {
            Ref<EntityStore> ref = archetypeChunk.getReferenceTo(index);
            if (cancels(
                    false,
                    true,
                    TempleDamageSystem.playerAttacker(event) != null,
                    protectionManager.isInProtectedLandArea(store, ref))) {
                cancel = true;
                // like vanilla's damage filters: a refused hit does not push the NPC either
                commandBuffer.tryRemoveComponent(ref, KnockbackComponent.getComponentType());
            }
        }
        if (cancel) {
            event.setCancelled(true);
        }
        if (debugSupplier.get()) {
            LOGGER.log(Level.INFO, "[NPCDamage] {0}", cancel ? "DENIED" : "ALLOWED");
        }
    }

    @Nullable
    @Override
    public Query<EntityStore> getQuery() {
        return protection.npcs().componentType();
    }

    @Nonnull
    @Override
    public Set<Dependency<EntityStore>> getDependencies() {
        return Collections.singleton(RootDependency.first());
    }
}
