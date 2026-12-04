package com.xytronix.forgottentemple.lab;

import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import java.util.logging.Level;
import javax.annotation.Nonnull;

public final class TempleLab {
    private TempleLab() {}

    public static void register(@Nonnull JavaPlugin plugin) {
        plugin.getCodecRegistry(Interaction.CODEC)
                .register(
                        TempleLabConditionInteraction.ID,
                        TempleLabConditionInteraction.class,
                        TempleLabConditionInteraction.CODEC);
        plugin.getChunkStoreRegistry().registerSystem(new TempleLabConsoleSystem(plugin.getLogger()));
        plugin.getLogger().at(Level.INFO).log("Registered Goblin Lab world state");
    }
}
