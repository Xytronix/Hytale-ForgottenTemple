package com.xytronix.forgottentemple.phasing;

import com.google.gson.JsonElement;
import com.hypixel.hytale.builtin.adventure.npcshop.npc.BarterShopExistsValidator;
import com.hypixel.hytale.server.npc.asset.builder.BuilderDescriptorState;
import com.hypixel.hytale.server.npc.asset.builder.BuilderSupport;
import com.hypixel.hytale.server.npc.asset.builder.InstructionType;
import com.hypixel.hytale.server.npc.asset.builder.holder.AssetHolder;
import com.hypixel.hytale.server.npc.corecomponents.builders.BuilderActionBase;
import com.hypixel.hytale.server.npc.instructions.Action;
import java.util.EnumSet;
import javax.annotation.Nonnull;

/**
 * NPC action type {@value #TYPE}: the vanilla {@code OpenBarterShop} config ({@code "Shop"}), registered under a fresh
 * FT id because {@code BuilderFactory.add} refuses duplicate names (b258/b297 BuilderFactory.java:44). Same reading
 * as the vanilla {@code BuilderActionOpenBarterShop} (b258/b297 npcshop/npc/builders/BuilderActionOpenBarterShop.java).
 */
public final class MerchantOpenBarterShopBuilder extends BuilderActionBase {
    public static final String TYPE = "ForgottenTemple_OpenBarterShop";

    private final AssetHolder shopId = new AssetHolder();

    @Nonnull
    @Override
    public String getShortDescription() {
        return "Open the barter shop UI for the current player (per-player stock in the Forgotten Temple when enabled)";
    }

    @Nonnull
    @Override
    public String getLongDescription() {
        return getShortDescription();
    }

    @Nonnull
    @Override
    public Action build(@Nonnull BuilderSupport builderSupport) {
        return new MerchantOpenBarterShopAction(this, builderSupport);
    }

    @Nonnull
    @Override
    public BuilderDescriptorState getBuilderDescriptorState() {
        return BuilderDescriptorState.Stable;
    }

    @Nonnull
    @Override
    public MerchantOpenBarterShopBuilder readConfig(@Nonnull JsonElement data) {
        requireAsset(
                data,
                "Shop",
                shopId,
                BarterShopExistsValidator.required(),
                BuilderDescriptorState.Stable,
                "The barter shop to open",
                null);
        requireInstructionType(EnumSet.of(InstructionType.Interaction));
        return this;
    }

    String getShopId(@Nonnull BuilderSupport support) {
        return shopId.get(support.getExecutionContext());
    }
}
