package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.builtin.adventure.worldevents.GlobalWorldEventManager;
import com.hypixel.hytale.builtin.adventure.worldevents.action.EventAction;
import com.hypixel.hytale.builtin.adventure.worldevents.event.WorldEvent;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import javax.annotation.Nonnull;

/**
 * End of {@code Goblin_Breach_First_Stage5} (FT override): the vanilla {@code GlobalEventStopAction e3f1c5d2} and
 * {@code GlobalEventStartAction 60fb3b60} (both without Fail), but only for the global first breach itself. A per-player
 * copy ({@link PhasedEvents#COPY_EVENT}) runs the same stages and must never stop or start the global ids.
 */
public class FirstBreachEndAction implements EventAction {
    public static final String ID = "ForgottenTemple_FirstBreachEnd";
    public static final BuilderCodec<FirstBreachEndAction> CODEC = BuilderCodec.builder(
                    FirstBreachEndAction.class, FirstBreachEndAction::new)
            .build();

    @Override
    public boolean apply(
            @Nonnull Ref<EntityStore> ref, @Nonnull CommandBuffer<EntityStore> buffer, @Nonnull WorldEvent event) {
        // Vanilla Stage5 stops the first breach and starts the perpetual one for every event reaching it; only FT's
        // per-player copies skip that (review 2 N5: an event started with another id keeps the vanilla behaviour).
        if (!PhasedEvents.COPY_EVENT.equals(event.asset)) {
            GlobalWorldEventManager.stopEvent(PhasedEvents.FIRST_EVENT_ID);
            GlobalWorldEventManager.startEvent(PhasedEvents.PERPETUAL_EVENT_ID);
        }
        return true;
    }
}
