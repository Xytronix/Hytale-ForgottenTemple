package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.builtin.adventure.shop.barter.BarterItemStack;
import com.hypixel.hytale.builtin.adventure.shop.barter.BarterPage;
import com.hypixel.hytale.builtin.adventure.shop.barter.BarterShopAsset;
import com.hypixel.hytale.builtin.adventure.shop.barter.BarterShopState;
import com.hypixel.hytale.builtin.adventure.shop.barter.BarterTrade;
import com.hypixel.hytale.builtin.adventure.shop.barter.TradeSlot;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.entity.ItemUtils;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.modules.item.ItemModule;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * The vanilla barter page ({@code Pages/BarterPage.ui}, same selectors, translations and trade rules as
 * {@link BarterPage}, b258/b297 shop/barter/BarterPage.java:80-306) reading and writing the opening player's own stock
 * from {@link MerchantStock} instead of the global {@link BarterShopState}. The clock is the vanilla shop clock
 * ({@link BarterShopState#getShopGameTime}: the default world's time, since the temple pauses its own).
 */
final class MerchantBarterPage extends InteractiveCustomUIPage<BarterPage.BarterEventData> {
    private static final int CARDS_PER_ROW = 3;

    @Nullable
    private final BarterShopAsset shopAsset;

    private final UUID player;

    MerchantBarterPage(@Nonnull PlayerRef playerRef, @Nonnull String shopId) {
        super(playerRef, CustomPageLifetime.CanDismissOrCloseThroughInteraction, BarterPage.BarterEventData.CODEC);
        this.shopAsset = BarterShopAsset.getAssetMap().getAsset(shopId);
        this.player = playerRef.getUuid();
    }

    /** The player's stock plus the trades of its seed. */
    private record View(
            @Nonnull BarterTrade[] trades,
            @Nonnull int[] stock,
            @Nullable Instant nextRefresh) {}

    @Nonnull
    private View view(@Nonnull BarterShopAsset asset, @Nonnull Instant now) {
        int days = asset.getRefreshInterval() == null
                ? 0
                : asset.getRefreshInterval().getDays();
        BarterStock.Entry entry = MerchantStock.stock()
                .current(
                        player,
                        asset.getId(),
                        now,
                        days,
                        asset.getRestockHour(),
                        seed -> maxStock(trades(asset, seed)),
                        () -> ThreadLocalRandom.current().nextLong());
        return new View(trades(asset, entry.seed), entry.stock, entry.nextRefresh);
    }

    /** Vanilla {@code ShopInstanceState.getResolvedTrades} / {@code resolveTradeSlots} for one seed. */
    @Nonnull
    static BarterTrade[] trades(@Nonnull BarterShopAsset asset, long seed) {
        if (!asset.hasTradeSlots()) {
            return asset.getTrades() != null ? asset.getTrades() : new BarterTrade[0];
        }
        TradeSlot[] slots = asset.getTradeSlots();
        if (slots == null || slots.length == 0) {
            return new BarterTrade[0];
        }
        Random random = new Random(seed);
        List<BarterTrade> out = new ArrayList<>();
        for (TradeSlot slot : slots) {
            out.addAll(slot.resolve(random));
        }
        return out.toArray(new BarterTrade[0]);
    }

    @Nonnull
    private static int[] maxStock(@Nonnull BarterTrade[] trades) {
        int[] out = new int[trades.length];
        for (int i = 0; i < trades.length; i++) {
            out[i] = trades[i].getMaxStock();
        }
        return out;
    }

    private static boolean isTradeValid(@Nonnull BarterTrade trade) {
        if (!ItemModule.exists(trade.getOutput().getItemId())) {
            return false;
        }
        for (BarterItemStack input : trade.getInput()) {
            if (!ItemModule.exists(input.getItemId())) {
                return false;
            }
        }
        return true;
    }

    @Nonnull
    private static String safeItemId(@Nonnull String itemId) {
        return ItemModule.exists(itemId) ? itemId : BlockType.UNKNOWN_KEY;
    }

    @Nullable
    private ItemContainer inventory(@Nonnull Store<EntityStore> store) {
        Ref<EntityStore> entity = playerRef.getReference();
        if (entity == null || store.getComponent(entity, Player.getComponentType()) == null) {
            return null;
        }
        return InventoryComponent.getCombined(store, entity, InventoryComponent.HOTBAR_FIRST);
    }

    @Override
    public void build(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull UICommandBuilder commandBuilder,
            @Nonnull UIEventBuilder eventBuilder,
            @Nonnull Store<EntityStore> store) {
        if (shopAsset == null) {
            return;
        }
        commandBuilder.append("Pages/BarterPage.ui");
        String titleKey = shopAsset.getDisplayNameKey() != null ? shopAsset.getDisplayNameKey() : shopAsset.getId();
        commandBuilder.set("#ShopTitle.Text", Message.translation(titleKey));

        Instant now = BarterShopState.getShopGameTime(store);
        View view = view(shopAsset, now);
        Message refresh = refreshText(view.nextRefresh(), now);
        if (refresh != null) {
            commandBuilder.set("#RefreshTimer.Text", refresh);
        }
        commandBuilder.clear("#TradeGrid");
        ItemContainer inventory = inventory(store);

        BarterTrade[] trades = view.trades();
        for (int i = 0; i < trades.length; i++) {
            BarterTrade trade = trades[i];
            String selector = "#TradeGrid[" + i + "]";
            commandBuilder.append("#TradeGrid", "Pages/BarterTradeRow.ui");
            commandBuilder.set(
                    selector + " #OutputSlot.ItemId",
                    safeItemId(trade.getOutput().getItemId()));
            int outputQty = trade.getOutput().getQuantity();
            commandBuilder.set(selector + " #OutputQuantity.Text", outputQty > 1 ? String.valueOf(outputQty) : "");
            if (trade.getInput().length > 0) {
                String inputItemId = trade.getInput()[0].getItemId();
                int inputQty = requirements(trade.getInput()).get(inputItemId);
                commandBuilder.set(selector + " #InputSlot.ItemId", safeItemId(inputItemId));
                commandBuilder.set(selector + " #InputQuantity.Text", inputQty > 1 ? String.valueOf(inputQty) : "");
            }
            setCard(commandBuilder, selector, trade, i < view.stock().length ? view.stock()[i] : 0, inventory, true);
            eventBuilder.addEventBinding(
                    CustomUIEventBindingType.Activating,
                    selector + " #TradeButton",
                    EventData.of("TradeIndex", String.valueOf(i)).append("Quantity", "1"),
                    false);
            eventBuilder.addEventBinding(
                    CustomUIEventBindingType.RightClicking,
                    selector + " #TradeButton",
                    EventData.of("TradeIndex", String.valueOf(i)).append("Quantity", "1"),
                    false);
        }
        int remainder = trades.length % CARDS_PER_ROW;
        if (remainder > 0) {
            for (int s = 0; s < CARDS_PER_ROW - remainder; s++) {
                commandBuilder.append("#TradeGrid", "Pages/BarterGridSpacer.ui");
            }
        }
    }

    /** Affordability and stock of one card (vanilla build and updateAfterTrade). */
    private static void setCard(
            @Nonnull UICommandBuilder commandBuilder,
            @Nonnull String selector,
            @Nonnull BarterTrade trade,
            int stock,
            @Nullable ItemContainer inventory,
            boolean initial) {
        boolean tradeValid = isTradeValid(trade);
        if (trade.getInput().length > 0) {
            Map<String, Integer> requirements = requirements(trade.getInput());
            String firstInput = trade.getInput()[0].getItemId();
            boolean canAfford = false;
            int playerHas = 0;
            if (tradeValid && inventory != null) {
                playerHas = countRemovable(inventory, firstInput);
                canAfford = canRemove(inventory, requirements, 1);
            }
            commandBuilder.set(selector + " #InputSlotBorder.Background", canAfford ? "#2a5a3a" : "#5a2a2a");
            commandBuilder.set(
                    selector + " #HaveNeedLabel.Text",
                    Message.translation("server.barter.customUI.barterPage.quantityStock")
                            .param("count", playerHas));
            commandBuilder.set(selector + " #HaveNeedLabel.Style.TextColor", canAfford ? "#3d913f" : "#962f2f");
        }
        if (!tradeValid) {
            commandBuilder.set(selector + " #Stock.Visible", false);
            commandBuilder.set(selector + " #OutOfStockOverlay.Visible", true);
            commandBuilder.set(
                    selector + " #OutOfStockLabel.Text",
                    Message.translation("server.barter.customUI.barterPage.invalidItem"));
            commandBuilder.set(selector + " #OutOfStockLabel.Style.TextColor", "#cc8844");
            commandBuilder.set(selector + " #TradeButton.Disabled", true);
            commandBuilder.set(selector + " #TradeButton.Style.Disabled.Background", "#4a3020");
        } else if (stock <= 0) {
            commandBuilder.set(selector + " #Stock.Visible", false);
            commandBuilder.set(selector + " #OutOfStockOverlay.Visible", true);
            commandBuilder.set(
                    selector + " #OutOfStockLabel.Text",
                    Message.translation("server.barter.customUI.barterPage.noStock"));
            commandBuilder.set(selector + " #OutOfStockLabel.Style.TextColor", "#cc4444");
            commandBuilder.set(selector + " #TradeButton.Disabled", true);
            commandBuilder.set(selector + " #TradeButton.Style.Disabled.Background", "#4a2020");
        } else {
            if (!initial) {
                commandBuilder.set(selector + " #Stock.Visible", true);
                commandBuilder.set(selector + " #OutOfStockOverlay.Visible", false);
                commandBuilder.set(selector + " #TradeButton.Disabled", false);
                commandBuilder.set(selector + " #TradeButton.Style.Default.Background", "#1e2a3a");
            }
            commandBuilder.set(
                    selector + " #Stock.TextSpans",
                    Message.translation("server.barter.customUI.barterPage.inStock")
                            .param("count", stock));
        }
    }

    @Override
    public void handleDataEvent(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull Store<EntityStore> store,
            @Nonnull BarterPage.BarterEventData data) {
        if (shopAsset == null) {
            return;
        }
        int tradeIndex = data.getTradeIndex();
        int requestedQuantity = data.getQuantity();
        if (requestedQuantity <= 0) {
            return;
        }
        Instant now = BarterShopState.getShopGameTime(store);
        View view = view(shopAsset, now);
        if (tradeIndex < 0 || tradeIndex >= view.trades().length) {
            return;
        }
        BarterTrade trade = view.trades()[tradeIndex];
        if (!isTradeValid(trade)) {
            return;
        }
        int currentStock = tradeIndex < view.stock().length ? view.stock()[tradeIndex] : 0;
        if (currentStock <= 0) {
            return;
        }
        Ref<EntityStore> entity = playerRef.getReference();
        if (entity == null || store.getComponent(entity, Player.getComponentType()) == null) {
            return;
        }
        ItemContainer inventory = InventoryComponent.getCombined(store, entity, InventoryComponent.HOTBAR_FIRST);
        Map<String, Integer> requirements = requirements(trade.getInput());
        int quantity = affordable(inventory, requirements, Math.min(requestedQuantity, currentStock));
        if (quantity <= 0) {
            return;
        }
        List<ItemStack> payments = payments(requirements, quantity);
        if (payments == null) {
            return;
        }
        // Reserve the stock first: two pages of the same player cannot both spend the last unit.
        if (!MerchantStock.stock().take(player, shopAsset.getId(), tradeIndex, quantity)) {
            return;
        }
        if (!inventory.removeItemStacks(payments).succeeded()) {
            MerchantStock.stock().giveBack(player, shopAsset.getId(), tradeIndex, quantity);
            return;
        }
        ItemStack outputStack =
                new ItemStack(trade.getOutput().getItemId(), trade.getOutput().getQuantity() * quantity);
        ItemStack remainder = inventory.addItemStack(outputStack).getRemainder();
        if (remainder != null && !remainder.isEmpty()) {
            int added = outputStack.getQuantity() - remainder.getQuantity();
            if (added > 0) {
                Player.notifyPickupItem(entity, outputStack.withQuantity(added), null, store);
            }
            ItemUtils.dropItem(entity, remainder, store);
        } else {
            Player.notifyPickupItem(entity, outputStack, null, store);
        }
        updateAfterTrade(store);
    }

    private void updateAfterTrade(@Nonnull Store<EntityStore> store) {
        UICommandBuilder commandBuilder = new UICommandBuilder();
        View view = view(shopAsset, BarterShopState.getShopGameTime(store));
        ItemContainer inventory = inventory(store);
        BarterTrade[] trades = view.trades();
        for (int i = 0; i < trades.length; i++) {
            setCard(
                    commandBuilder,
                    "#TradeGrid[" + i + "]",
                    trades[i],
                    i < view.stock().length ? view.stock()[i] : 0,
                    inventory,
                    false);
        }
        sendUpdate(commandBuilder, new UIEventBuilder(), false);
    }

    @Nonnull
    private static Map<String, Integer> requirements(@Nonnull BarterItemStack[] inputs) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (BarterItemStack input : inputs) {
            out.merge(input.getItemId(), input.getQuantity(), Integer::sum);
        }
        return out;
    }

    @Nullable
    private static List<ItemStack> payments(@Nonnull Map<String, Integer> requirements, int quantity) {
        List<ItemStack> out = new ArrayList<>(requirements.size());
        for (Map.Entry<String, Integer> e : requirements.entrySet()) {
            long required = (long) e.getValue() * quantity;
            if (required < 1L || required > Integer.MAX_VALUE) {
                return null;
            }
            out.add(new ItemStack(e.getKey(), (int) required));
        }
        return out;
    }

    private static boolean canRemove(
            @Nonnull ItemContainer container, @Nonnull Map<String, Integer> requirements, int quantity) {
        List<ItemStack> payments = payments(requirements, quantity);
        return payments != null && container.canRemoveItemStacks(payments);
    }

    private static int affordable(
            @Nonnull ItemContainer container, @Nonnull Map<String, Integer> requirements, int limit) {
        int lower = 0;
        int upper = limit;
        while (lower < upper) {
            int middle = lower + (int) (((long) upper - lower + 1L) / 2L);
            if (canRemove(container, requirements, middle)) {
                lower = middle;
            } else {
                upper = middle - 1;
            }
        }
        return lower;
    }

    private static int countRemovable(@Nonnull ItemContainer container, @Nonnull String itemId) {
        ItemStack unit = new ItemStack(itemId, 1);
        int matching = container.countItemStacks(unit::isStackableWith);
        return affordable(container, Map.of(itemId, 1), matching);
    }

    /** Vanilla {@code BarterPage.getRefreshTimerText} (b258/b297 BarterPage.java:440-482) for the player's restock. */
    @Nullable
    private Message refreshText(@Nullable Instant nextRefresh, @Nonnull Instant now) {
        if (shopAsset == null || shopAsset.getRefreshInterval() == null || nextRefresh == null) {
            return null;
        }
        Duration remaining = Duration.between(now, nextRefresh);
        if (remaining.isNegative() || remaining.isZero()) {
            return null;
        }
        long secondsPerDay = Duration.ofDays(1).toSeconds();
        long days = nextRefresh.getEpochSecond() / secondsPerDay - now.getEpochSecond() / secondsPerDay;
        String time = LocalTime.of(shopAsset.getRestockHour(), 0).toString();
        if (days <= 0) {
            return Message.translation("server.barter.customUI.barterPage.restocksToday")
                    .param("restockTime", time);
        } else if (days == 1) {
            return Message.translation("server.barter.customUI.barterPage.restocksTomorrow")
                    .param("restockTime", time);
        }
        return Message.translation("server.barter.customUI.barterPage.restocksInDays")
                .param("days", (int) days);
    }
}
