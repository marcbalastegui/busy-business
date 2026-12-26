package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.core.life.LocalStore;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import net.minecraft.world.entity.Entity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A player buying at a neighbour's store (DESIGN.md 6), on Minecraft's own trading screen. The goods are the ones in
 * the store and the emeralds go into its till. Prices have cents and the player pays with whole emeralds, so goods are
 * sold in the smallest lot whose price is close to a whole number; it is rounded up, as with any shopkeeper.
 */
public final class StoreTrade implements Merchant {
    /** A lot is fair enough if it costs at most this much more than its goods one by one. */
    private static final double ROUNDING = 1.12;
    private static final int BIGGEST_LOT = 16;

    /** Goods sold together for whole emeralds. */
    public record Lot(String good, int units, int emeralds) {}

    /** Who is buying at each store now: one at a time, and the villagers wait. */
    private static final java.util.Map<UUID, StoreTrade> OPEN = new java.util.HashMap<>();

    private final ServerLevel level;
    private final ShopWorld.VillageEntry village;
    /** The goods, the store's id and the neighbour who keeps it (null for a seller from outside). */
    private final Shop shop;
    private final UUID storeId;
    private final UUID keeperPerson;
    private final Entity keeper;
    /** Whether the keeper is still serving (open, behind the counter). */
    private final java.util.function.BooleanSupplier serving;
    private final int day;
    private final List<Lot> lots;
    private MerchantOffers offers = new MerchantOffers();
    private Player buyer;

    private StoreTrade(ServerLevel level, ShopWorld.VillageEntry village, Shop shop, UUID storeId, UUID keeperPerson,
                       Entity keeper, java.util.function.BooleanSupplier serving) {
        this.level = level;
        this.village = village;
        this.shop = shop;
        this.storeId = storeId;
        this.keeperPerson = keeperPerson;
        this.keeper = keeper;
        this.serving = serving;
        this.day = ShopService.today(village);
        this.lots = lots(shop);
        for (Lot l : lots) {
            offers.add(new EmeraldOffer(new ItemCost(Items.EMERALD, l.emeralds()), java.util.Optional.empty(),
                    new ItemStack(shop.sector().equals(io.github.marcbalastegui.busybusiness.core.life.Stores.MEALS) ? Diners.dish(ShopService.item(l.good()))
                            : ShopService.item(l.good()), l.units()), shop.stockOf(l.good()) / l.units(), fakes -> {
                        if (buyer != null) Contraband.paidWithFakes(level, village, buyer.getUUID(), keeperPerson, shop.id(), fakes);
                    }));
        }
    }

    /** What the store sells to a player now. */
    public static List<Lot> lots(LocalStore store) { return lots(store.shop()); }

    /** What a shop of the village sells to a player now. */
    public static List<Lot> lots(Shop shop) {
        List<Lot> out = new ArrayList<>();
        for (var e : shop.prices().entrySet()) {
            long price = e.getValue();
            int most = Math.min(Math.min(BIGGEST_LOT, shop.stockOf(e.getKey())),
                    new ItemStack(ShopService.item(e.getKey())).getMaxStackSize());
            Lot best = null;
            double bestRate = Double.MAX_VALUE;
            for (int n = 1; n <= most && bestRate > ROUNDING; n++) {
                int emeralds = (int) ((n * price + 99) / 100);
                double rate = emeralds * 100.0 / (n * price);
                if (rate < bestRate && emeralds <= 64) {
                    best = new Lot(e.getKey(), n, emeralds);
                    bestRate = rate;
                }
            }
            if (best != null) out.add(best);
        }
        return out;
    }

    /** Opens the store for this player. Returns false, and tells them why, if it cannot be. */
    public static boolean open(ServerLevel level, ShopWorld.VillageEntry v, LocalStore store, Villager keeper, ServerPlayer player) {
        return open(player, new StoreTrade(level, v, store.shop(), store.id(), store.keeper(), keeper,
                () -> Neighbours.serves(level, v, store, keeper)), Neighbours.nameOf(v, store));
    }

    /** Opens the stall of a seller from outside on market day (DESIGN.md 6). */
    public static boolean openVendor(ServerLevel level, ShopWorld.VillageEntry v, Shop shop, Entity seller,
                                     java.util.function.BooleanSupplier serving, ServerPlayer player) {
        return open(player, new StoreTrade(level, v, shop, shop.id(), null, seller, serving),
                Component.translatable("busybusiness.vendor.name"));
    }

    private static boolean open(ServerPlayer player, StoreTrade trade, Component name) {
        if (isBusy(trade.storeId)) {
            player.displayClientMessage(Component.translatable("busybusiness.neighbour.busy"), true);
            return false;
        }
        if (trade.lots.isEmpty()) {
            player.displayClientMessage(Component.translatable("busybusiness.neighbour.sold_out"), true);
            return false;
        }
        trade.buyer = player;
        var id = player.openMenu(new SimpleMenuProvider((n, inventory, p) -> new Menu(n, inventory, trade), name));
        if (id.isEmpty()) return false;
        OPEN.put(trade.storeId, trade);
        player.sendMerchantOffers(id.getAsInt(), trade.offers, 0, 0, false, false);
        return true;
    }

    /** Whether a player is buying at this store: its stock must not change under their hands. */
    static boolean isBusy(UUID store) {
        StoreTrade t = OPEN.get(store);
        if (t == null) return false;
        if (t.getTradingPlayer() != null) return true;
        OPEN.remove(store);
        return false;
    }

    /** Null closes the screen: the player walked off, the keeper left or a new day brought other goods and prices. */
    @Override
    public Player getTradingPlayer() {
        if (buyer == null || buyer.isRemoved() || keeper.isRemoved() || buyer.distanceToSqr(keeper) > 64
                || day != ShopService.today(village) || !serving.getAsBoolean()) return null;
        return buyer;
    }

    @Override
    public void setTradingPlayer(Player player) {
        buyer = player;
        if (player == null) OPEN.remove(storeId, this);
    }

    /** The player has paid and taken a lot: it leaves the shelves and the emeralds go into the till. */
    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        Lot lot = lots.get(offers.indexOf(offer));
        long before = shop.till();
        shop.sell(lot.good(), lot.units());
        shop.addToTill(Math.max(0, lot.emeralds() * 100L - (shop.till() - before)));
        if (buyer != null && keeperPerson != null) village.life.standing().bought(buyer.getUUID(), keeperPerson);
        level.playSound(null, keeper.blockPosition(), getNotifyTradeSound(), keeper.getSoundSource(), 0.8f, 1f);
        ShopWorld.get(level).setDirty();
    }

    @Override
    public MerchantOffers getOffers() { return offers; }
    @Override
    public void overrideOffers(MerchantOffers offers) { this.offers = offers; }
    @Override
    public void notifyTradeUpdated(ItemStack stack) {}
    @Override
    public int getVillagerXp() { return 0; }
    @Override
    public void overrideXp(int xp) {}
    @Override
    public boolean showProgressBar() { return false; }
    @Override
    public SoundEvent getNotifyTradeSound() { return SoundEvents.VILLAGER_YES; }

    /** True only while {@link Menu} moves a whole stack: Minecraft then takes any other merchant for an entity. */
    private boolean moving;

    @Override
    public boolean isClientSide() { return moving; }

    private static final class Menu extends MerchantMenu {
        private final StoreTrade trade;

        Menu(int id, net.minecraft.world.entity.player.Inventory inventory, StoreTrade trade) {
            super(id, inventory, trade);
            this.trade = trade;
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            trade.moving = true;
            try {
                return super.quickMoveStack(player, index);
            } finally {
                trade.moving = false;
            }
        }
    }
}
