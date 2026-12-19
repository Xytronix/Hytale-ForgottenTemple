package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.protocol.InteractionState;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.WaitForDataFrom;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.SimpleInstantInteraction;
import javax.annotation.Nonnull;

public class SharedLabCondition extends SimpleInstantInteraction {
    public static final String ID = "ForgottenTemple_SharedLab";

    public static final BuilderCodec<SharedLabCondition> CODEC = BuilderCodec.builder(
                    SharedLabCondition.class, SharedLabCondition::new, SimpleInstantInteraction.CODEC)
            .documentation("Succeeds unless Forgotten Temple phasing is active in this world (the lab is shared).")
            .build();

    @Override
    protected void firstRun(
            @Nonnull InteractionType type,
            @Nonnull InteractionContext context,
            @Nonnull CooldownHandler cooldownHandler) {
        context.getState().state = Phasing.isActive(
                        context.getCommandBuffer().getExternalData().getWorld())
                ? InteractionState.Failed
                : InteractionState.Finished;
    }

    @Nonnull
    @Override
    public WaitForDataFrom getWaitForDataFrom() {
        return WaitForDataFrom.Server;
    }
}
