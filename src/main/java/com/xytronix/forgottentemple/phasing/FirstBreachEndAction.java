package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.builtin.adventure.worldevents.GlobalWorldEventManager;
import com.hypixel.hytale.builtin.adventure.worldevents.action.EventAction;
import com.hypixel.hytale.builtin.adventure.worldevents.event.WorldEvent;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import javax.annotation.Nonnull;

public class FirstBreachEndAction implements EventAction {
    public static final String ID = "ForgottenTemple_FirstBreachEnd";
    public static final BuilderCodec<FirstBreachEndAction> CODEC = BuilderCodec.builder(
                    FirstBreachEndAction.class, FirstBreachEndAction::new)
            .build();

    @Override
    public boolean apply(
            @Nonnull Ref<EntityStore> ref, @Nonnull CommandBuffer<EntityStore> buffer, @Nonnull WorldEvent event) {
        if (!PhasedEvents.COPY_EVENT.equals(event.asset)) {
            GlobalWorldEventManager.stopEvent(PhasedEvents.FIRST_EVENT_ID);
            GlobalWorldEventManager.startEvent(PhasedEvents.PERPETUAL_EVENT_ID);
        }
        return true;
    }
}
