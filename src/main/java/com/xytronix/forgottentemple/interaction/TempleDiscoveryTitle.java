package com.xytronix.forgottentemple.interaction;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.protocol.packets.interface_.EventTitleStyle;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.EventTitleUtil;
import com.xytronix.forgottentemple.protection.TempleProtectionManager;

public final class TempleDiscoveryTitle {
    static final String TITLE_KEY = "server.instances.forgotten_temple.title";
    static final String SUBTITLE_KEY = "server.instances.forgotten_temple.subtitle";
    static final String ICON = "Forgotten_Temple.png";

    private final TempleProtectionManager protectionManager;

    public TempleDiscoveryTitle(TempleProtectionManager protectionManager) {
        this.protectionManager = protectionManager;
    }

    public void onPlayerReady(PlayerReadyEvent event) {
        World world = event.getPlayer().getWorld();
        if (world == null || !protectionManager.isTempleWorld(world)) {
            return;
        }
        Ref<EntityStore> ref = event.getPlayerRef();
        world.execute(() -> {
            if (!ref.isValid()) {
                return;
            }
            PlayerRef playerRef = ref.getStore().getComponent(ref, PlayerRef.getComponentType());
            if (playerRef == null) {
                return;
            }
            EventTitleUtil.showEventTitleToPlayer(
                    playerRef,
                    Message.translation(TITLE_KEY),
                    Message.translation(SUBTITLE_KEY),
                    EventTitleStyle.Major,
                    ICON,
                    EventTitleUtil.DEFAULT_DURATION,
                    EventTitleUtil.DEFAULT_FADE_DURATION,
                    EventTitleUtil.DEFAULT_FADE_DURATION);
        });
    }
}
