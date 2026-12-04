package com.xytronix.forgottentemple.protection;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.dependency.Dependency;
import com.hypixel.hytale.component.dependency.RootDependency;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.knockback.KnockbackComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageCause;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.Collections;
import java.util.Set;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public class TempleDamageSystem extends EntityEventSystem<EntityStore, Damage> {

    private static final Logger LOGGER = Logger.getLogger(TempleDamageSystem.class.getName());

    private final TempleProtectionManager protectionManager;
    private final Supplier<Boolean> disablePvPSupplier;
    private final Supplier<Boolean> disableFallDamageSupplier;
    private final Supplier<Boolean> godModeSupplier;
    private final Supplier<Boolean> safeSpawnSupplier;
    private final Supplier<Boolean> debugSupplier;

    public TempleDamageSystem(
            TempleProtectionManager protectionManager,
            Supplier<Boolean> disablePvPSupplier,
            Supplier<Boolean> disableFallDamageSupplier,
            Supplier<Boolean> godModeSupplier,
            Supplier<Boolean> safeSpawnSupplier,
            Supplier<Boolean> debugSupplier) {
        super(Damage.class);
        this.protectionManager = protectionManager;
        this.disablePvPSupplier = disablePvPSupplier;
        this.disableFallDamageSupplier = disableFallDamageSupplier;
        this.godModeSupplier = godModeSupplier;
        this.safeSpawnSupplier = safeSpawnSupplier;
        this.debugSupplier = debugSupplier;
    }

    /**
     * Whether damage to a player is refused before PvP is looked at. Whole-temple switches cover the spawn area too;
     * {@code /ft spawn safe} only adds protection inside it: no damage of any kind (mobs, fall, PvP, environment).
     */
    static boolean cancelsPlayerDamage(
            boolean fall, boolean victimAtSpawn, boolean godMode, boolean safeSpawn, boolean noFallDamage) {
        if (godMode || (safeSpawn && victimAtSpawn)) {
            return true;
        }
        return fall && noFallDamage;
    }

    /**
     * Whether a player's hit on another player is refused. {@code /ft world pvp off} refuses it everywhere;
     * {@code /ft spawn safe} also refuses hits from a player standing in the spawn area.
     */
    static boolean cancelsPvP(boolean pvpDisabled, boolean safeSpawn, boolean attackerAtSpawn, boolean victimAtSpawn) {
        return pvpDisabled || (safeSpawn && (attackerAtSpawn || victimAtSpawn));
    }

    @Override
    public void handle(
            int index,
            @Nonnull ArchetypeChunk<EntityStore> archetypeChunk,
            @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commandBuffer,
            @Nonnull Damage event) {

        boolean debug = debugSupplier.get();

        if (event.isCancelled()) {
            return;
        }

        World world = store.getExternalData().getWorld();
        if (world == null || !protectionManager.isTempleWorld(world)) {
            return;
        }

        Ref<EntityStore> victimRef = archetypeChunk.getReferenceTo(index);

        Player victimPlayer = store.getComponent(victimRef, Player.getComponentType());
        PlayerRef victimPlayerRef = store.getComponent(victimRef, PlayerRef.getComponentType());
        if (victimPlayer == null || victimPlayerRef == null) {
            return;
        }

        DamageCause cause = DamageCause.getAssetMap().getAsset(event.getDamageCauseIndex());
        boolean fall = cause != null && "Fall".equalsIgnoreCase(cause.getId());
        boolean godMode = godModeSupplier.get();
        boolean safeSpawn = safeSpawnSupplier.get();
        boolean victimAtSpawn = safeSpawn && protectionManager.isInProtectedLandArea(store, victimRef);
        if (debug) {
            LOGGER.log(Level.INFO, "[Damage] cause={0} godMode={1} safeSpawn={2} victimAtSpawn={3}", new Object[] {
                cause, godMode, safeSpawn, victimAtSpawn
            });
        }

        if (cancelsPlayerDamage(fall, victimAtSpawn, godMode, safeSpawn, disableFallDamageSupplier.get())) {
            if (debug) {
                LOGGER.log(Level.INFO, "[Damage] DENIED - player protection (god mode, safe spawn or fall damage)");
            }
            event.setCancelled(true);
            if (victimAtSpawn && !godMode) {
                commandBuffer.tryRemoveComponent(victimRef, KnockbackComponent.getComponentType());
            }
            return;
        }

        PlayerRef attackerPlayerRef = playerAttacker(event);
        if (attackerPlayerRef == null) {
            return;
        }

        boolean attackerAtSpawn = false;
        if (safeSpawn) {
            Transform attackerTransform = attackerPlayerRef.getTransform();
            var attackerPos = attackerTransform == null ? null : attackerTransform.getPosition();
            attackerAtSpawn =
                    attackerPos != null && protectionManager.isInProtectedLandArea(attackerPos.x, attackerPos.z);
        }
        if (cancelsPvP(disablePvPSupplier.get(), safeSpawn, attackerAtSpawn, victimAtSpawn)) {
            if (debug) {
                LOGGER.log(Level.INFO, "[Damage] DENIED - PvP (disabled, or attacker in the safe spawn area)");
            }
            event.setCancelled(true);
            if (attackerAtSpawn) {
                commandBuffer.tryRemoveComponent(victimRef, KnockbackComponent.getComponentType());
            }
        }
    }

    /** The player behind an entity or projectile damage source, or null when no player caused the damage. */
    @Nullable
    static PlayerRef playerAttacker(@Nonnull Damage event) {
        if (!(event.getSource() instanceof Damage.EntitySource entitySource)) {
            return null;
        }
        Ref<EntityStore> attackerRef = entitySource.getRef();
        if (attackerRef == null || !attackerRef.isValid()) {
            return null;
        }
        Store<EntityStore> attackerStore = attackerRef.getStore();
        if (attackerStore == null) {
            return null;
        }
        try {
            if (attackerStore.getComponent(attackerRef, Player.getComponentType()) == null) {
                return null;
            }
            return attackerStore.getComponent(attackerRef, PlayerRef.getComponentType());
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    @Override
    public Query<EntityStore> getQuery() {
        return PlayerRef.getComponentType();
    }

    @Nonnull
    @Override
    public Set<Dependency<EntityStore>> getDependencies() {
        return Collections.singleton(RootDependency.first());
    }
}
