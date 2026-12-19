package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.npc.NPCPlugin;
import com.xytronix.forgottentemple.ForgottenTempleMod;
import com.xytronix.forgottentemple.lab.TempleLabState;
import java.util.logging.Level;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public final class MerchantStock {
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static volatile BarterStock stock;

    private MerchantStock() {}

    static void register(@Nonnull JavaPlugin plugin) {
        stock = new BarterStock(
                plugin.getDataDirectory().resolve("merchant_stock.json"),
                message -> LOGGER.at(Level.WARNING).log("%s", message));
        try {
            NPCPlugin.get()
                    .registerCoreComponentType(MerchantOpenBarterShopBuilder.TYPE, MerchantOpenBarterShopBuilder::new);
        } catch (IllegalArgumentException alreadyRegistered) {
            LOGGER.at(Level.WARNING).log(
                    "NPC action %s is already registered (plugin reloaded?); restart the server to load the new one",
                    MerchantOpenBarterShopBuilder.TYPE);
        }
    }

    static void shutdown() {
        BarterStock current = stock;
        if (current != null) {
            current.close();
        }
    }

    static boolean isActive(@Nullable World world) {
        ForgottenTempleMod mod = ForgottenTempleMod.getInstance();
        return mod != null && mod.isPerPlayerMerchantStock() && TempleLabState.isTempleWorld(world);
    }

    @Nonnull
    static BarterStock stock() {
        BarterStock current = stock;
        if (current == null) {
            throw new IllegalStateException("merchant stock not registered");
        }
        return current;
    }
}
