package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.core.life.LocalStore;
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
    private final LocalStore store;
    private final Villager keeper;
    private final int day;
    private final List<Lot> lots;
    private MerchantOffers offers = new MerchantOffers();
    private Player buyer;

    private StoreTrade(ServerLevel level, ShopWorld.VillageEntry village, LocalStore store, Villager keeper) {
        this.level = level;
        this.village = village;
        this.store = store;
        this.keeper = keeper;
        this.day = ShopService.today(village);
        this.lots = lots(store);
        for (Lot l : lots) {
            offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, l.emeralds()),
                    new ItemStack(ShopService.item(l.good()), l.units()), store.shop().stockOf(l.good()) / l.units(), 0, 0));
        }
    }

    /** What the store sells to a player now. */
    public static List<Lot> lots(LocalStore store) {
        List<Lot> out = new ArrayList<>();
        for (var e : store.shop().prices().entrySet()) {
            long price = e.getValue();
            int most = Math.min(Math.min(BIGGEST_LOT, store.shop().stockOf(e.getKey())),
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
        if (isBusy(store.id())) {
            player.displayClientMessage(Component.translatable("busybusiness.neighbour.busy"), true);
            return false;
        }
        StoreTrade trade = new StoreTrade(level, v, store, keeper);
        if (trade.lots.isEmpty()) {
            player.displayClientMessage(Component.translatable("busybusiness.neighbour.sold_out"), true);
            return false;
        }
        trade.buyer = player;
        var id = player.openMenu(new SimpleMenuProvider((n, inventory, p) -> new Menu(n, inventory, trade),
                Neighbours.nameOf(v, store)));
        if (id.isEmpty()) return false;
        OPEN.put(store.id(), trade);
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
        if (buyer == null || buyer.isRemoved() || buyer.distanceToSqr(keeper) > 64 || day != ShopService.today(village)
                || !Neighbours.serves(level, village, store, keeper)) return null;
        return buyer;
    }

    @Override
    public void setTradingPlayer(Player player) {
        buyer = player;
        if (player == null) OPEN.remove(store.id(), this);
    }

    /** The player has paid and taken a lot: it leaves the shelves and the emeralds go into the till. */
    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        Lot lot = lots.get(offers.indexOf(offer));
        long before = store.shop().till();
        store.shop().sell(lot.good(), lot.units());
        store.shop().addToTill(Math.max(0, lot.emeralds() * 100L - (store.shop().till() - before)));
        if (buyer != null && store.keeper() != null) village.life.standing().bought(buyer.getUUID(), store.keeper());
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
