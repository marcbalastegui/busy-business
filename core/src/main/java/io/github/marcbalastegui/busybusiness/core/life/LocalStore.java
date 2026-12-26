package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.shop.Shop;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A store a villager runs (DESIGN.md 6). Its shelves, prices and till are a {@link Shop} like the player's, so
 * customers treat both the same; what is special is the keeper, who decides what to buy and what to ask for it.
 */
public final class LocalStore {
    final Shop shop;
    final int openedDay;
    /** The villager who runs it, or null while the town hall looks for a buyer. */
    UUID keeper;
    double markup;
    int badDays;
    int unpaidWeeks;
    /** Last day of the auction, or -1. */
    int auctionEnds = -1;
    /** What a unit of each good costs, on average over what is in store. */
    final Map<String, Long> costs = new HashMap<>();

    LocalStore(Shop shop, int openedDay, UUID keeper, double markup) {
        this.shop = shop;
        this.openedDay = openedDay;
        this.keeper = keeper;
        this.markup = markup;
    }

    public Shop shop() { return shop; }
    public UUID id() { return shop.id(); }
    public String sector() { return shop.sector(); }
    public int openedDay() { return openedDay; }
    public UUID keeper() { return keeper; }
    public boolean isForSale() { return keeper == null; }
    /** An eating house: it sells meals to whoever sits down there, and nothing to take home. */
    public boolean isEatery() { return Stores.MEALS.equals(shop.sector()); }

    /** Who has eaten here today (not saved). */
    final java.util.Set<UUID> ate = new java.util.HashSet<>();
}
