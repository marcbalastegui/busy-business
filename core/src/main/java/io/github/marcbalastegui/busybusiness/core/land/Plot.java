package io.github.marcbalastegui.busybusiness.core.land;

import io.github.marcbalastegui.busybusiness.core.bank.Bill;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * A rectangle of village land between four corner markers (DESIGN.md 4.7), or a stall in the square that the
 * town hall rents out. Corners are inclusive block coordinates.
 */
public final class Plot {
    public enum Kind { PLOT, STALL }

    static final String MARKET = "market:";

    private final String id;
    private final Kind kind;
    private final int x1, z1, x2, z2;
    private UUID holder;
    private long purchasePrice;
    private int heldSince;
    private int leavingDay = -1;
    private int failedTaxBills;
    private Shop shop;
    private boolean neighbour;
    private final List<Bill> bills = new ArrayList<>();

    Plot(String id, Kind kind, int xa, int za, int xb, int zb) {
        this.id = id;
        this.kind = kind;
        this.x1 = Math.min(xa, xb);
        this.z1 = Math.min(za, zb);
        this.x2 = Math.max(xa, xb);
        this.z2 = Math.max(za, zb);
    }

    /** Stable id: also the id of the plot as a loan's collateral. */
    public String id() { return id; }
    public Kind kind() { return kind; }
    /** One of the fixed stalls of the village's market (DESIGN.md 6). */
    public boolean inMarket() { return kind == Kind.STALL && id.startsWith(MARKET); }
    public int x1() { return x1; }
    public int z1() { return z1; }
    public int x2() { return x2; }
    public int z2() { return z2; }
    public int width() { return x2 - x1 + 1; }
    public int depth() { return z2 - z1 + 1; }
    public int area() { return width() * depth(); }
    public double centreX() { return (x1 + x2) / 2.0; }
    public double centreZ() { return (z1 + z2) / 2.0; }

    /** The company that owns the plot or rents the stall; null while it belongs to the town hall. */
    public UUID holder() { return holder; }
    /** A stall a villager's store has (DESIGN.md 6): the holder is the store, which pays its rent from its till. */
    public boolean isNeighbours() { return neighbour; }
    /** What the holder paid for it (0 for a stall). */
    public long purchasePrice() { return purchasePrice; }
    public int heldSince() { return heldSince; }
    /** Failed tax bills since the plot was bought (DESIGN.md 4.7: three steps). */
    public int failedTaxBills() { return failedTaxBills; }
    /** The shop standing on it, or null. */
    public Shop shop() { return shop; }
    public List<Bill> bills() { return Collections.unmodifiableList(bills); }
    /** A stall being left: the last day of rent; -1 if not leaving. */
    public int leavingDay() { return leavingDay; }

    public boolean overlaps(int xa, int za, int xb, int zb) {
        return Math.max(Math.min(xa, xb), x1) <= Math.min(Math.max(xa, xb), x2)
                && Math.max(Math.min(za, zb), z1) <= Math.min(Math.max(za, zb), z2);
    }

    void take(UUID holder, long price, int day) {
        this.holder = holder;
        this.purchasePrice = price;
        this.heldSince = day;
        this.failedTaxBills = 0;
        this.leavingDay = -1;
    }

    /** Back to the town hall: whatever shop stood on it loses its premises. */
    void release() {
        holder = null;
        purchasePrice = 0;
        leavingDay = -1;
        failedTaxBills = 0;
        neighbour = false;
        if (shop != null) {
            shop.setPremises(false);
            shop = null;
        }
    }

    void setNeighbours(boolean neighbour) { this.neighbour = neighbour; }
    void setShop(Shop shop) { this.shop = shop; }
    void setLeavingDay(int day) { this.leavingDay = day; }
    void addBill(Bill bill) { bills.add(bill); }
    int countFailedTax() { return ++failedTaxBills; }
    void restoreFailedTax(int n) { failedTaxBills = n; }
}
