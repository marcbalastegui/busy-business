package io.github.marcbalastegui.busybusiness.core.region;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;

/**
 * The muleteer's load while he is in a village (Marc, 31 Dec): he sells only to those who sell, shops and eating houses,
 * never to a player.
 */
public final class FishCart {
    /** What the shops pay him, over the value of the fish: as for any other goods from outside. */
    public static final double TO_SHOPS = 0.75;

    private int fresh, salted;
    private long cents;

    public FishCart(int fresh, int salted, long cents) {
        this.fresh = fresh;
        this.salted = salted;
        this.cents = cents;
    }

    public int left(String good) { return good.equals(DefaultCatalog.FRESH_FISH) ? fresh : good.equals(DefaultCatalog.SALT_FISH) ? salted : 0; }
    public long cents() { return cents; }

    /** Robbed of this part of what is left (0 to 1): fresh and salted. */
    int[] rob(double part) {
        int[] out = {(int) Math.round(fresh * part), (int) Math.round(salted * part)};
        fresh -= out[0];
        salted -= out[1];
        return out;
    }

    public static long price(Catalog catalog, String good) { return Math.max(1, Math.round(catalog.good(good).baseValue() * TO_SHOPS)); }

    /** A shop takes so many, and has paid for them. */
    public void sold(String good, int units, long paid) {
        if (units < 0 || units > left(good)) throw new IllegalArgumentException(units + " " + good);
        if (good.equals(DefaultCatalog.FRESH_FISH)) fresh -= units;
        else salted -= units;
        cents += paid;
    }
}
