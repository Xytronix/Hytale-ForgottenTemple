package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.protocol.InteractionState;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.WaitForDataFrom;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.SimpleInstantInteraction;
import com.hypixel.hytale.server.core.universe.world.World;
import javax.annotation.Nonnull;

/**
 * Succeeds (runs {@code Next}) only while phasing is active in the temple world, else fails so {@code Failed} runs the
 * 1.1.1 chain. No side effects, so the simulation pass may run it as well. Used by the Goblin bench to check the ACTING
 * player's own power ({@code ForgottenTemple_LabCondition goblin_lab_power}) instead of the world's augment tags.
 */
public class CraftPhasedInteraction extends SimpleInstantInteraction {
    public static final String ID = "ForgottenTemple_Phased";

    public static final BuilderCodec<CraftPhasedInteraction> CODEC = BuilderCodec.builder(
                    CraftPhasedInteraction.class, CraftPhasedInteraction::new, SimpleInstantInteraction.CODEC)
            .documentation("Succeeds only while Forgotten Temple per-player phasing is active in the temple world;"
                    + " fails otherwise so Failed runs the shared chain.")
            .build();

    @Override
    protected void firstRun(
            @Nonnull InteractionType type,
            @Nonnull InteractionContext context,
            @Nonnull CooldownHandler cooldownHandler) {
        World world = context.getCommandBuffer().getExternalData().getWorld();
        context.getState().state = Phasing.isActive(world) ? InteractionState.Finished : InteractionState.Failed;
    }

    @Nonnull
    @Override
    public WaitForDataFrom getWaitForDataFrom() {
        return WaitForDataFrom.Server;
    }
}
