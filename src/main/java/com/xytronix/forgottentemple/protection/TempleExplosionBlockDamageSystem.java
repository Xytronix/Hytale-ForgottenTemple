package com.xytronix.forgottentemple.protection;

import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.dependency.Dependency;
import com.hypixel.hytale.component.dependency.RootDependency;
import com.hypixel.hytale.component.system.WorldEventSystem;
import com.hypixel.hytale.server.core.event.events.ecs.DamageBlockEvent;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.Collections;
import java.util.Set;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.annotation.Nonnull;

public class TempleExplosionBlockDamageSystem extends WorldEventSystem<EntityStore, DamageBlockEvent> {

    private static final Logger LOGGER = Logger.getLogger(TempleExplosionBlockDamageSystem.class.getName());

    private final TempleProtectionManager protectionManager;
    private final Supplier<Boolean> debugSupplier;

    public TempleExplosionBlockDamageSystem(
            TempleProtectionManager protectionManager, Supplier<Boolean> debugSupplier) {
        super(DamageBlockEvent.class);
        this.protectionManager = protectionManager;
        this.debugSupplier = debugSupplier;
    }

    @Override
    public void handle(
            @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commandBuffer,
            @Nonnull DamageBlockEvent event) {
        World world = store.getExternalData().getWorld();
        if (world == null || !protectionManager.isTempleWorld(world)) {
            return;
        }
        var targetBlock = event.getTargetBlock();
        int x = targetBlock.x();
        int y = targetBlock.y();
        int z = targetBlock.z();
        if (protectionManager.shouldDenyBlockBreak(world, x, y, z, event.getBlockType())) {
            if (debugSupplier.get()) {
                LOGGER.log(Level.INFO, "[ExplosionDamage] DENIED at ({0},{1},{2})", new Object[] {x, y, z});
            }
            event.setCancelled(true);
        }
    }

    @Nonnull
    @Override
    public Set<Dependency<EntityStore>> getDependencies() {
        return Collections.singleton(RootDependency.first());
    }
}
