package com.xytronix.forgottentemple.interaction;

import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.event.events.player.PlayerConnectEvent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.SpawnUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.xytronix.forgottentemple.protection.TempleProtectionManager;
import java.util.UUID;
import java.util.logging.Level;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public final class TempleRejoinGuard {

    /** Where a player whose last world is gone lands in the temple. */
    @FunctionalInterface
    public interface Landing {
        /**
         * @param current where Hytale put the player (e.g. their instance return point), or {@code null} when that is
         *     outside the temple (stranded)
         * @return the landing spot, or {@code null} to keep {@code current}
         */
        @Nullable
        Transform apply(@Nonnull World temple, @Nonnull UUID player, @Nullable Transform current);
    }

    private static final Transform FRAGMENT_PORTAL = new Transform(4975.5, 161.5, 5054.5);

    private final String templeWorldName;
    private final TempleProtectionManager protectionManager;
    private final Landing landing;
    private final HytaleLogger logger;

    public TempleRejoinGuard(
            @Nonnull String templeWorldName,
            @Nonnull TempleProtectionManager protectionManager,
            @Nonnull Landing landing,
            @Nonnull HytaleLogger logger) {
        this.templeWorldName = templeWorldName;
        this.protectionManager = protectionManager;
        this.landing = landing;
        this.logger = logger;
    }

    @Nonnull
    public static Transform fragmentPortal() {
        return FRAGMENT_PORTAL.clone();
    }

    @Nonnull
    public PlayerConnectEvent onPlayerConnect(@Nonnull PlayerConnectEvent event) {
        World world = event.getWorld();
        if (world == null || !templeWorldName.equalsIgnoreCase(world.getName())) {
            return event;
        }
        Holder<EntityStore> holder = event.getHolder();
        Player player = holder.getComponent(Player.getComponentType());
        TransformComponent transform = holder.getComponent(TransformComponent.getComponentType());
        if (player == null || transform == null) {
            return event;
        }
        String lastWorld = player.getPlayerConfigData().getWorld();
        boolean lastWorldGone = lastWorld != null && Universe.get().getWorld(lastWorld) == null;
        if (!lastWorldGone) {
            return event;
        }
        // Hytale has already applied the player's instance return point (InstancesPlugin, EARLY); a fragment's return
        // point is the fragment portal, behind the electric fence, which phasing may not allow for this player.
        boolean stranded = isStranded(true, transform.getPosition().x, transform.getPosition().z);
        Transform target = landing.apply(world, event.getPlayerRef().getUuid(), stranded ? null : transform.getTransform());
        if (target == null) {
            return event;
        }
        logger.at(Level.INFO).log(
                "Player %s came back from the removed world %s to %s%s; moved to %s",
                event.getPlayerRef().getUsername(),
                lastWorld,
                transform.getPosition(),
                stranded ? " outside the temple" : "",
                target.getPosition());
        SpawnUtil.applyTransform(holder, target);
        return event;
    }

    boolean isStranded(boolean lastWorldGone, double x, double z) {
        return lastWorldGone && !protectionManager.isInProtectedLandArea(x, z);
    }
}
