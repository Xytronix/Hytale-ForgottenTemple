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

/**
 * Setting {@code PerPlayerMerchantStock} (default off): per-player barter stock for the temple merchant. Vanilla keeps
 * one global stock per shop ({@code BarterShopState}); FT's role override of {@code Temple_Kweebec_Merchant} opens
 * shops through the FT action {@value MerchantOpenBarterShopBuilder#TYPE}, which shows FT's
 * {@link MerchantBarterPage} with the player's own stock ({@code merchant_stock.json}, vanilla restock schedule) while
 * the setting is on and the NPC is in the temple world, and the vanilla page with the global stock otherwise.
 */
public final class MerchantStock {
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static volatile BarterStock stock;

    private MerchantStock() {}

    static void register(@Nonnull JavaPlugin plugin) {
        stock = new BarterStock(
                plugin.getDataDirectory().resolve("merchant_stock.json"),
                message -> LOGGER.at(Level.WARNING).log("%s", message));
        // FT sets up after every core plugin (implicit edges, Mod.calculateLoadOrder); NPC builders are read later in
        // LoadAssetEvent, so the type exists before FT's role override is parsed.
        try {
            NPCPlugin.get()
                    .registerCoreComponentType(MerchantOpenBarterShopBuilder.TYPE, MerchantOpenBarterShopBuilder::new);
        } catch (IllegalArgumentException alreadyRegistered) {
            // BuilderFactory.add refuses a second registration (plugin reload): the first one stays in use.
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

    /** Per-player stock applies: the setting is on and the merchant is in the temple world. */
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
