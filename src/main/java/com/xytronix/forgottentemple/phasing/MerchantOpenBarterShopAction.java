package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.builtin.adventure.shop.barter.BarterPage;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.CustomUIPage;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.corecomponents.ActionBase;
import com.hypixel.hytale.server.npc.instructions.ExecutionSupport;
import com.hypixel.hytale.server.npc.sensorinfo.InfoProvider;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Opens the barter shop for the interacting player: FT's per-player {@link MerchantBarterPage} while
 * {@code PerPlayerMerchantStock} is on and the NPC is in the temple world, else the vanilla {@link BarterPage} with
 * the global stock (exactly what vanilla {@code ActionOpenBarterShop.execute} opens, b258/b297
 * npcshop/npc/ActionOpenBarterShop.java:33-50).
 */
final class MerchantOpenBarterShopAction extends ActionBase {
    private final String shopId;

    MerchantOpenBarterShopAction(@Nonnull MerchantOpenBarterShopBuilder builder, @Nonnull BuilderSupport support) {
        super(builder);
        this.shopId = builder.getShopId(support);
    }

    @Override
    public boolean canExecute(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull ExecutionSupport executionSupport,
            @Nullable InfoProvider sensorInfo,
            double dt,
            @Nonnull Store<EntityStore> store) {
        return super.canExecute(ref, executionSupport, sensorInfo, dt, store)
                && executionSupport.getStateSupport().getInteractionIterationTarget() != null;
    }

    @Override
    public boolean execute(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull ExecutionSupport executionSupport,
            @Nullable InfoProvider sensorInfo,
            double dt,
            @Nonnull Store<EntityStore> store) {
        super.execute(ref, executionSupport, sensorInfo, dt, store);
        Ref<EntityStore> target = executionSupport.getStateSupport().getInteractionIterationTarget();
        if (target == null) {
            return false;
        }
        PlayerRef playerRef = store.getComponent(target, PlayerRef.getComponentType());
        Player player = store.getComponent(target, Player.getComponentType());
        if (playerRef == null || player == null) {
            return false;
        }
        CustomUIPage page = MerchantStock.isActive(store.getExternalData().getWorld())
                ? new MerchantBarterPage(playerRef, shopId)
                : new BarterPage(playerRef, shopId);
        player.getPageManager().openCustomPage(ref, store, page);
        return true;
    }
}
