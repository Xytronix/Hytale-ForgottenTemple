package com.xytronix.forgottentemple.lab;

import com.hypixel.hytale.builtin.augmentblocks.progression.AugmentProgression;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.system.DelayedSystem;
import com.hypixel.hytale.component.system.tick.RunWhenPausedSystem;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.xytronix.forgottentemple.phasing.Phasing;
import java.util.logging.Level;
import javax.annotation.Nonnull;

public final class TempleLabConsoleSystem extends DelayedSystem<ChunkStore> implements RunWhenPausedSystem<ChunkStore> {
    private static final float INTERVAL_SECONDS = 1.0f;

    private final HytaleLogger logger;
    private volatile boolean disabled;

    public TempleLabConsoleSystem(@Nonnull HytaleLogger logger) {
        super(INTERVAL_SECONDS);
        this.logger = logger;
    }

    @Override
    public void delayedTick(float dt, int systemIndex, @Nonnull Store<ChunkStore> store) {
        if (disabled) {
            return;
        }
        World world = store.getExternalData().getWorld();
        // With phasing active the console level is per player (ConsoleBreach adds it per breach opener); the universe
        // flag stays where it is. With phasing off this is 1.1.1: the world console raises the universe flag.
        if (!TempleLabState.isTempleWorld(world) || Phasing.isActive(world)) {
            return;
        }
        try {
            raiseBreachDuration(world);
        } catch (LinkageError failure) {
            disabled = true;
            logger.at(Level.WARNING).withCause(failure).log(
                    "Goblin Lab console disabled: this server's augment or game flag API is not supported");
        }
    }

    private void raiseBreachDuration(@Nonnull World world) {
        String key = TempleLabState.BREACH_DURATION_FLAG;
        int level = TempleLabState.getLevel(null, world, null, key);
        int universeLevel = AugmentProgression.getLevel(key);
        if (level > universeLevel) {
            AugmentProgression.raise(key, level);
            logger.at(Level.INFO).log(
                    "Goblin Lab console in %s reached level %d, raised universe flag '%s' from %d to %d",
                    world.getName(), level, key, universeLevel, level);
        }
    }
}
