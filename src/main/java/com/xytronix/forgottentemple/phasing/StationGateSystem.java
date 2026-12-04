package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.builtin.triggervolumes.component.IgnoreTriggerVolumes;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.GameMode;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.teleport.PendingTeleport;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.permissions.PermissionsModule;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.xytronix.forgottentemple.lab.TempleLabState;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import javax.annotation.Nonnull;
import org.joml.Vector3d;

/**
 * Per-player station effects that need the player's position, while phasing is active in the temple: the electric
 * fence gate ({@link FenceGate}: players without their own power are put back in front of the fence) and the teleporter
 * pads ({@link PadLink}: players with their own teleporter are moved to the partner pad). It never changes world blocks,
 * volumes or flags.
 *
 * <p>Vanilla pad volumes: they teleport on ENTER whenever the WORLD teleporter is {@code Active} (a world upgraded in
 * 1.1.1 before phasing was switched on). While phasing is active every player near a pad carries vanilla's
 * {@link IgnoreTriggerVolumes} marker (checked before the volume's ENTER, {@code TriggerVolumeTickingSystem.isTriggerExempt}),
 * so only FT decides who teleports; the marker is removed again as soon as the player is away from the pads or phasing
 * is not active (also near a pad), and in every other world, so a marker saved with a player does not outlive it.
 */
final class StationGateSystem extends EntityTickingSystem<EntityStore> {
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    /** After a pad teleport the player must leave both pads (and this long must pass) before the next one. */
    static final long PAD_COOLDOWN_MS = 2000;

    private final Map<UUID, Long> padCooldown = new ConcurrentHashMap<>();

    /** A player left the server: forget their pad cooldown (it only matters while they are online). */
    void forget(@Nonnull UUID player) {
        padCooldown.remove(player);
    }

    /**
     * FT's pad marker for a player in the temple: {@code TRUE} put it on, {@code FALSE} take it off, {@code null} leave
     * it. Only while phasing is active and only near a pad; with phasing off it goes at once, also near a pad, so the
     * vanilla pads work again (review 2 N1b).
     */
    @javax.annotation.Nullable
    static Boolean padMarker(boolean active, boolean nearPad, boolean ignoring) {
        boolean wanted = active && nearPad;
        return wanted == ignoring ? null : wanted;
    }

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        return Query.and(PlayerRef.getComponentType(), TransformComponent.getComponentType());
    }

    @Override
    public void tick(
            float dt,
            int index,
            @Nonnull ArchetypeChunk<EntityStore> chunk,
            @Nonnull Store<EntityStore> store,
            @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        World world = store.getExternalData().getWorld();
        if (!TempleLabState.isTempleWorld(world)) {
            // A player who left the temple (respawn, teleport, logout near a pad) while FT's pad marker was on keeps
            // it, also saved with the player: remove it so trigger volumes in other worlds fire again. Vanilla never
            // puts this marker on players (only TriggerVolumesPlugin registers it and TriggerVolumeTickingSystem reads
            // it, b258/b297 :285), so a player carrying it got it from here.
            if (chunk.getArchetype().contains(IgnoreTriggerVolumes.getComponentType())) {
                commandBuffer.removeComponent(chunk.getReferenceTo(index), IgnoreTriggerVolumes.getComponentType());
            }
            return;
        }
        TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
        PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
        Vector3d pos = transform == null ? null : transform.getPosition();
        if (pos == null || player == null) {
            return;
        }
        boolean active = Phasing.isActive(world);
        boolean nearPad = PadLink.near(pos.x, pos.y, pos.z);
        boolean ignoring = chunk.getArchetype().contains(IgnoreTriggerVolumes.getComponentType());
        Ref<EntityStore> ref = chunk.getReferenceTo(index);
        Boolean marker = padMarker(active, nearPad, ignoring);
        if (marker == Boolean.TRUE) {
            commandBuffer.putComponent(ref, IgnoreTriggerVolumes.getComponentType(), IgnoreTriggerVolumes.INSTANCE);
        } else if (marker == Boolean.FALSE) {
            commandBuffer.removeComponent(ref, IgnoreTriggerVolumes.getComponentType());
        }
        if (!active) {
            return;
        }
        UUID uuid = player.getUuid();
        boolean inRoom = FenceGate.inRoom(pos.x, pos.y, pos.z);
        PadLink pad = PadLink.at(pos.x, pos.y, pos.z);
        if (pad == null) {
            Long until = padCooldown.get(uuid);
            if (until != null && System.currentTimeMillis() >= until) {
                padCooldown.remove(uuid);
            }
            if (!inRoom) {
                return;
            }
        }
        var archetype = chunk.getArchetype();
        if (archetype.contains(Teleport.getComponentType()) || archetype.contains(PendingTeleport.getComponentType())) {
            return;
        }
        if (inRoom
                && FenceGate.shouldPush(pos.x, pos.y, pos.z, Phasing.level(uuid, LabStations.POWER))
                && !exempt(chunk.getComponent(index, Player.getComponentType()), uuid)) {
            commandBuffer.putComponent(
                    ref,
                    Teleport.getComponentType(),
                    Teleport.createForPlayer(
                            new Vector3d(FenceGate.BACK_X, FenceGate.BACK_Y, FenceGate.BACK_Z),
                            new Rotation3f(0f, (float) Math.PI, 0f)));
            LabStations.FENCE_PUSHES.incrementAndGet();
            LOGGER.at(Level.INFO).log(
                    "Phasing: fence pushed %s back from %.1f,%.1f,%.1f (generator not powered)",
                    player.getUsername(), pos.x, pos.y, pos.z);
            return;
        }
        if (pad == null || padCooldown.containsKey(uuid) || Phasing.level(uuid, LabStations.TELEPORTER) < 1) {
            return;
        }
        padCooldown.put(uuid, System.currentTimeMillis() + PAD_COOLDOWN_MS);
        commandBuffer.putComponent(
                ref,
                Teleport.getComponentType(),
                Teleport.createForPlayer(
                        new Vector3d(pad.toX, pad.toY, pad.toZ),
                        new Rotation3f((float) Math.toRadians(pad.pitchDeg), (float) Math.toRadians(pad.yawDeg), 0f)));
        LabStations.PAD_TELEPORTS.incrementAndGet();
        LOGGER.at(Level.INFO).log("Phasing: %s used the %s teleporter pad", player.getUsername(), pad);
    }

    /** Creative players and FT admins are never pushed by the fence (review F13). */
    private static boolean exempt(@javax.annotation.Nullable Player player, @Nonnull UUID uuid) {
        return (player != null && player.getGameMode() == GameMode.Creative)
                || PermissionsModule.get().hasPermission(uuid, "forgottentemple.admin");
    }
}
