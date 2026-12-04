package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.builtin.augmentblocks.AugmentBlock;
import com.hypixel.hytale.builtin.augmentblocks.AugmentBlocksUtils;
import com.hypixel.hytale.builtin.augmentblocks.config.AugmentBlockUpgradeLevel;
import com.hypixel.hytale.builtin.augmentblocks.progression.AugmentProgression;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.BlockPosition;
import com.hypixel.hytale.protocol.InteractionState;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.WaitForDataFrom;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.MaterialQuantity;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.SimpleInstantInteraction;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Per-player upgrade of a Goblin Lab station, in front of the station's vanilla Use chain (assets put the vanilla
 * chain under {@code Failed}). With phasing active in the temple it upgrades the station for the acting player only:
 * reads the next level and its cost from the block's own {@code AugmentBlock} config (vanilla
 * {@code AugmentUpgrades.tryUpgrade}, release/pre identical), checks the player's own {@code RequiredAugmentTags}
 * (as per-player levels: tag {@code goblin_lab_power} = the player's power level), takes the cost from the acting
 * player, raises the player's level in {@link PhaseStore} and refreshes their view. It never changes world blocks,
 * block entities, flags or volumes. With phasing off, outside the temple or on a block without an AugmentBlock it
 * fails, so {@code Failed} runs vanilla.
 *
 * <p>The Ancient Gateway ({@link Phasing#GATE}) is paid once per player but stays one shared block: see
 * {@link #decideGate}. Its repair changes the world block only when the first player pays for it, exactly as vanilla's
 * upgrade does.
 */
public class PhasedUpgradeInteraction extends SimpleInstantInteraction {
    public static final String ID = "ForgottenTemple_PhasedUpgrade";

    public static final BuilderCodec<PhasedUpgradeInteraction> CODEC = BuilderCodec.builder(
                    PhasedUpgradeInteraction.class, PhasedUpgradeInteraction::new, SimpleInstantInteraction.CODEC)
            .documentation("Upgrades a Goblin Lab station for the acting player only while Forgotten Temple phasing is"
                    + " on in the temple world. Fails otherwise, so Failed runs the vanilla chain.")
            .build();

    /** Called on the world thread after a player's level rose through this interaction. */
    public interface Listener {
        void upgraded(
                @Nonnull Ref<EntityStore> actor,
                @Nonnull PlayerRef player,
                @Nonnull World world,
                @Nonnull String key,
                int level);
    }

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();

    public static void addListener(@Nonnull Listener listener) {
        LISTENERS.add(listener);
    }

    private static final UseConfirm CONFIRM = new UseConfirm();

    /** A player left the server: their pending cost preview is dropped. */
    static void forget(@Nonnull java.util.UUID player) {
        CONFIRM.forget(player);
    }

    /** What a Use would do for this player; pure decision, unit tested. */
    enum Outcome {
        UPGRADE,
        MAXED,
        NEEDS_POWER,
        NOT_A_STATION
    }

    static Outcome decide(
            @Nullable String key,
            int playerLevel,
            int offset,
            int maxLevel,
            @Nonnull String[] required,
            int powerLevel) {
        if (key == null || !Phasing.isPhasedKey(key) || maxLevel <= 0) {
            return Outcome.NOT_A_STATION;
        }
        int reached = Math.max(0, playerLevel - offset);
        if (reached >= maxLevel) {
            return Outcome.MAXED;
        }
        for (String tag : required) {
            if (LabStations.POWER.equals(tag) && powerLevel <= 0) {
                return Outcome.NEEDS_POWER;
            }
        }
        return Outcome.UPGRADE;
    }

    /** What a Use of the Ancient Gateway does while phasing is active; pure decision, unit tested. */
    enum GateOutcome {
        /** No power of the player's own: the vanilla chain shows the no-power message. */
        NEEDS_POWER,
        /** Paid: the vanilla chain (summon page, or the open breach's page). */
        VANILLA,
        /** Not paid: two-step payment; the world's gateway is already repaired and stays as it is. */
        PAY,
        /** Not paid and the world's gateway is still broken: two-step payment that also repairs it as vanilla does. */
        PAY_AND_REPAIR
    }

    static GateOutcome decideGate(int playerGate, int powerLevel, boolean worldRepaired) {
        if (powerLevel <= 0) {
            return GateOutcome.NEEDS_POWER;
        }
        if (playerGate >= 1) {
            return GateOutcome.VANILLA;
        }
        return worldRepaired ? GateOutcome.PAY : GateOutcome.PAY_AND_REPAIR;
    }

    @Override
    protected void firstRun(
            @Nonnull InteractionType type,
            @Nonnull InteractionContext context,
            @Nonnull CooldownHandler cooldownHandler) {
        var commandBuffer = context.getCommandBuffer();
        World world = commandBuffer.getExternalData().getWorld();
        Ref<EntityStore> actor = context.getEntity();
        PlayerRef player = actor == null ? null : commandBuffer.getComponent(actor, PlayerRef.getComponentType());
        BlockPosition target = context.getTargetBlock();
        AugmentBlock block =
                !Phasing.isActive(world) || player == null || target == null ? null : station(world, target);
        if (block != null && Phasing.GATE.equals(block.getProgressionKey())) {
            gate(context, world, actor, player, target, block);
            return;
        }
        if (block == null || !Phasing.isPhasedKey(block.getProgressionKey())) {
            context.getState().state = InteractionState.Failed;
            return;
        }
        context.getState().state = InteractionState.Finished;
        String key = block.getProgressionKey();
        int offset = block.getProgressionLevelOffset();
        int playerLevel = Phasing.level(player.getUuid(), key);
        AugmentBlockUpgradeLevel next = block.getLevel(Math.max(0, playerLevel - offset) + 1);
        String[] required = next == null ? new String[0] : next.getRequiredAugmentTags();
        Outcome outcome = decide(
                key,
                playerLevel,
                offset,
                block.getMaxLevel(),
                required == null ? new String[0] : required,
                Phasing.level(player.getUuid(), LabStations.POWER));
        switch (outcome) {
            case MAXED -> player.sendMessage(Message.raw("This station is fully upgraded for you."));
            case NEEDS_POWER -> player.sendMessage(Message.raw("Power your generator first."));
            case NOT_A_STATION -> context.getState().state = InteractionState.Failed;
            case UPGRADE -> {
                MaterialQuantity[] cost = next.getCost();
                if (cost != null && cost.length > 0) {
                    var inventory =
                            InventoryComponent.getCombined(commandBuffer, actor, InventoryComponent.HOTBAR_FIRST);
                    if (!inventory.canRemoveMaterials(Arrays.asList(cost), true, true)) {
                        CONFIRM.forget(player.getUuid());
                        player.sendMessage(Message.raw("You need " + describe(cost) + "."));
                        return;
                    }
                    String what = UseConfirm.target(target.x, target.y, target.z, key, playerLevel);
                    if (!CONFIRM.confirm(player.getUuid(), what, System.currentTimeMillis())) {
                        player.sendMessage(Message.raw("Upgrading costs " + describe(cost)
                                + ". Use the station again to pay and upgrade."));
                        return;
                    }
                    if (!inventory
                            .removeMaterials(Arrays.asList(cost), true, true, true)
                            .succeeded()) {
                        player.sendMessage(Message.raw("You need " + describe(cost) + "."));
                        return;
                    }
                }
                int level = offset + Math.max(0, playerLevel - offset) + 1;
                Phasing.store().raise(player.getUuid(), key, level);
                PhasingView.refresh(player);
                LOGGER.at(Level.INFO).log("Phasing: %s raised %s to %d", player.getUsername(), key, level);
                for (Listener listener : LISTENERS) {
                    try {
                        listener.upgraded(actor, player, world, key, level);
                    } catch (RuntimeException failure) {
                        LOGGER.at(Level.WARNING).withCause(failure).log("Phasing: upgrade listener failed");
                    }
                }
            }
        }
    }

    private static void gate(
            @Nonnull InteractionContext context,
            @Nonnull World world,
            @Nonnull Ref<EntityStore> actor,
            @Nonnull PlayerRef player,
            @Nonnull BlockPosition target,
            @Nonnull AugmentBlock block) {
        GateOutcome outcome = decideGate(
                Phasing.level(player.getUuid(), Phasing.GATE),
                Phasing.level(player.getUuid(), LabStations.POWER),
                block.isMaxed());
        if (outcome == GateOutcome.NEEDS_POWER || outcome == GateOutcome.VANILLA) {
            context.getState().state = InteractionState.Failed;
            return;
        }
        context.getState().state = InteractionState.Finished;
        AugmentBlockUpgradeLevel first = block.getLevel(1);
        MaterialQuantity[] cost = first == null ? null : first.getCost();
        if (cost != null && cost.length > 0) {
            var inventory = InventoryComponent.getCombined(
                    context.getCommandBuffer(), actor, InventoryComponent.HOTBAR_FIRST);
            if (!inventory.canRemoveMaterials(Arrays.asList(cost), true, true)) {
                CONFIRM.forget(player.getUuid());
                player.sendMessage(Message.raw("You need " + describe(cost) + "."));
                return;
            }
            String what = UseConfirm.target(target.x, target.y, target.z, Phasing.GATE, 0);
            if (!CONFIRM.confirm(player.getUuid(), what, System.currentTimeMillis())) {
                player.sendMessage(Message.raw(
                        "Repairing the Ancient Gateway costs " + describe(cost) + ". Use it again to pay."));
                return;
            }
            if (!inventory.removeMaterials(Arrays.asList(cost), true, true, true).succeeded()) {
                player.sendMessage(Message.raw("You need " + describe(cost) + "."));
                return;
            }
        }
        Phasing.store().raise(player.getUuid(), Phasing.GATE, 1);
        if (outcome == GateOutcome.PAY_AND_REPAIR) {
            repairWorldGate(world, target, block);
        }
        player.sendMessage(Message.raw("You repaired the Ancient Gateway. Use it again to open a breach."));
        LOGGER.at(Level.INFO).log(
                "Phasing: %s paid the Ancient Gateway%s",
                player.getUsername(),
                outcome == GateOutcome.PAY_AND_REPAIR ? " and repaired the world's gateway" : "");
    }

    /**
     * The world's side of vanilla {@code AugmentUpgrades.tryUpgrade} for the gateway's next level (release/pre identical:
     * level, save mark, {@code ReplaceBlock} or {@code State}, then {@code recordProgression}, which raises the flag only
     * in a played instance copy, as vanilla). The cost is taken by the caller from the acting player.
     */
    private static void repairWorldGate(
            @Nonnull World world, @Nonnull BlockPosition target, @Nonnull AugmentBlock block) {
        Ref<ChunkStore> ref = BlockModule.getBlockEntity(world, target.x, target.y, target.z);
        if (ref == null || !ref.isValid() || block.isMaxed()) {
            return;
        }
        Store<ChunkStore> chunkStore = ref.getStore();
        int level = block.getCurrentLevel() + 1;
        AugmentBlockUpgradeLevel next = block.getLevel(level);
        if (next == null) {
            return;
        }
        if (next.getReplaceBlock() != null) {
            AugmentBlocksUtils.replaceBlock(world, chunkStore, ref, next.getReplaceBlock());
        } else {
            block.setCurrentLevel(level);
            BlockModule.BlockStateInfo info = chunkStore.getComponent(ref, BlockModule.BlockStateInfo.getComponentType());
            if (info != null) {
                info.markNeedsSaving(chunkStore);
            }
            if (next.getState() != null) {
                AugmentBlocksUtils.applyState(world, chunkStore, ref, next.getState());
            }
        }
        String key = block.getProgressionKey();
        if (key != null && AugmentProgression.participates(world)) {
            int absolute = block.getProgressionLevelOffset() + level;
            AugmentProgression.raise(key, absolute);
            LOGGER.at(Level.INFO).log("Phasing: '%s' raised to %d", key, absolute);
        } else {
            LOGGER.at(Level.INFO).log(
                    "Phasing: world '%s' is not a played instance copy, '%s' not recorded", world.getName(), key);
        }
    }

    /**
     * The simulation pass must not charge or grant a second time; it only mirrors the server's branch, including the
     * station check (a block that is not a phased station fails, so its vanilla chain runs). It runs after the server
     * tick, so it must not decide again from levels the server tick just changed (a gateway payment would read as
     * "paid"); {@code SimpleInstantInteraction.simulateTick0} copies a server {@code Failed} into the simulation.
     */
    @Override
    protected void simulateFirstRun(
            @Nonnull InteractionType type,
            @Nonnull InteractionContext context,
            @Nonnull CooldownHandler cooldownHandler) {
        World world = context.getCommandBuffer().getExternalData().getWorld();
        BlockPosition target = context.getTargetBlock();
        Ref<EntityStore> actor = context.getEntity();
        AugmentBlock block = !Phasing.isActive(world) || actor == null || target == null ? null : station(world, target);
        context.getState().state = block != null
                        && (Phasing.isPhasedKey(block.getProgressionKey())
                                || Phasing.GATE.equals(block.getProgressionKey()))
                ? InteractionState.Finished
                : InteractionState.Failed;
    }

    @Nonnull
    @Override
    public WaitForDataFrom getWaitForDataFrom() {
        return WaitForDataFrom.Server;
    }

    @Nullable
    static AugmentBlock station(@Nonnull World world, @Nonnull BlockPosition pos) {
        Ref<ChunkStore> ref = BlockModule.getBlockEntity(world, pos.x, pos.y, pos.z);
        return ref == null || !ref.isValid() ? null : ref.getStore().getComponent(ref, AugmentBlock.getComponentType());
    }

    private static String describe(MaterialQuantity[] cost) {
        StringBuilder sb = new StringBuilder();
        for (MaterialQuantity q : cost) {
            if (!sb.isEmpty()) {
                sb.append(", ");
            }
            sb.append(q.getQuantity()).append(' ').append(q.getItemId());
        }
        return sb.toString();
    }
}
