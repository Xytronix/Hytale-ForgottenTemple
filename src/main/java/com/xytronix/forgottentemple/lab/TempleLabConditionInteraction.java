package com.xytronix.forgottentemple.lab;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.codec.validation.Validators;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.InteractionState;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.WaitForDataFrom;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.SimpleInstantInteraction;
import java.util.logging.Level;
import javax.annotation.Nonnull;

public class TempleLabConditionInteraction extends SimpleInstantInteraction {

    public static final String ID = "ForgottenTemple_LabCondition";

    public static final BuilderCodec<TempleLabConditionInteraction> CODEC = BuilderCodec.builder(
                    TempleLabConditionInteraction.class,
                    TempleLabConditionInteraction::new,
                    SimpleInstantInteraction.CODEC)
            .documentation(
                    "Succeeds while the Goblin Lab progression key is at least (or exactly) the given level. In the "
                            + "Forgotten Temple world the level comes from the lab itself, elsewhere from the game flag.")
            .appendInherited(
                    new KeyedCodec<>("Key", Codec.STRING), (o, v) -> o.key = v, o -> o.key, (o, p) -> o.key = p.key)
            .addValidator(Validators.nonNull())
            .add()
            .appendInherited(
                    new KeyedCodec<>("Level", Codec.INTEGER),
                    (o, v) -> o.level = v,
                    o -> Integer.valueOf(o.level),
                    (o, p) -> o.level = p.level)
            .add()
            .appendInherited(
                    new KeyedCodec<>("Exact", Codec.BOOLEAN),
                    (o, v) -> o.exact = v,
                    o -> Boolean.valueOf(o.exact),
                    (o, p) -> o.exact = p.exact)
            .add()
            .build();

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static volatile boolean disabled;

    private String key;
    private int level = 1;
    private boolean exact = false;

    @Override
    protected void firstRun(
            @Nonnull InteractionType type,
            @Nonnull InteractionContext context,
            @Nonnull CooldownHandler cooldownHandler) {
        int value = 0;
        if (!disabled) {
            try {
                value = TempleLabState.getLevel(
                        context.getEntity(),
                        context.getCommandBuffer().getExternalData().getWorld(),
                        context.getTargetBlock(),
                        key);
            } catch (LinkageError failure) {
                disabled = true;
                LOGGER.at(Level.WARNING).withCause(failure).log(
                        "Goblin Lab condition disabled: this server's augment or game flag API is not supported");
            }
        }
        boolean passes = exact ? value == level : value >= level;
        context.getState().state = passes ? InteractionState.Finished : InteractionState.Failed;
    }

    @Nonnull
    @Override
    public WaitForDataFrom getWaitForDataFrom() {
        return WaitForDataFrom.Server;
    }
}
