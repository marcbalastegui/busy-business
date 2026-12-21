package io.github.marcbalastegui.busybusiness.core.land;

import io.github.marcbalastegui.busybusiness.core.bank.Bank;
import io.github.marcbalastegui.busybusiness.core.bank.Bill;
import io.github.marcbalastegui.busybusiness.core.bank.Collateral;
import io.github.marcbalastegui.busybusiness.core.bank.Concept;
import io.github.marcbalastegui.busybusiness.core.bank.DefaulterRegistry;
import io.github.marcbalastegui.busybusiness.core.bank.Loan;
import io.github.marcbalastegui.busybusiness.core.bank.Location;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.village.Village;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The village town hall as landlord and tax collector (DESIGN.md 4.6 and 4.7): it rents out stalls in the
 * square, sells plots, charges a small weekly land tax, takes back the land of those who do not pay, and puts
 * everything it collects into the village treasury.
 *
 * <p>Call {@link #morning(int)} once per game day, after {@link Bank#startDay(int)}.
 */
public final class TownHall {
    private final UUID id;
    private final Village village;
    private final Bank bank;
    private final DefaulterRegistry registry;
    private final Location square;
    private final LandTuning tuning;
    private final List<Plot> plots = new ArrayList<>();
    /** Villagers' houses and workstations: no plot may cover them (the Minecraft layer reports them). */
    private final List<int[]> buildings = new ArrayList<>();
    private final Set<Bill> seenBills = new HashSet<>();
    /** Other bills the town hall collects: licence fees, grants to give back (DESIGN.md 3). */
    private final List<Bill> otherBills = new ArrayList<>();
    /** Companies on the town hall's listing, and the day they last owed nothing (or -1). */
    private final Map<UUID, Integer> listedSettledSince = new LinkedHashMap<>();

    /** Opens the stalls of the square: one per {@code villagersPerStall} villagers living there today. */
    public TownHall(UUID id, Village village, Bank bank, DefaulterRegistry registry, Location square,
                    LandTuning tuning) {
        this.id = id;
        this.village = village;
        this.bank = bank;
        this.registry = registry;
        this.square = square;
        this.tuning = tuning;
        int stalls = Math.max(tuning.minStalls(), village.villagers().size() / tuning.villagersPerStall());
        int side = tuning.stallSide();
        for (int i = 0; i < stalls; i++) {
            // A row of stalls on one side of the square, a block apart.
            int x = square.x() - stalls * (side + 1) / 2 + i * (side + 1);
            int z = square.z() + 4;
            plots.add(new Plot("stall:" + id + ":" + i, Plot.Kind.STALL, x, z, x + side - 1, z + side - 1));
        }
    }

    public UUID id() { return id; }
    public Location square() { return square; }
    public LandTuning tuning() { return tuning; }
    public List<Plot> plots() { return Collections.unmodifiableList(plots); }

    /** How the town hall appears on bills and on the defaulters' register. */
    public String source() { return "townhall:" + id; }

    public List<Plot> stalls() {
        return plots.stream().filter(p -> p.kind() == Plot.Kind.STALL).toList();
    }

    public List<Plot> heldBy(UUID company) {
        return plots.stream().filter(p -> company.equals(p.holder())).toList();
    }

    public Optional<Plot> plot(String plotId) {
        return plots.stream().filter(p -> p.id().equals(plotId)).findFirst();
    }

    /** A villager's house or workstation (inclusive corners): plots may not cover it. */
    public void addBuilding(int xa, int za, int xb, int zb) {
        buildings.add(new int[]{xa, za, xb, zb});
    }

    // ---------------------------------------------------------------- prices

    public Zone zoneOf(double x, double z) {
        double d = Math.hypot(x - square.x(), z - square.z());
        if (d <= tuning.centreRadius()) return Zone.CENTRE;
        if (d <= tuning.quarterRadius()) return Zone.QUARTER;
        return Zone.OUTSKIRTS;
    }

    /** The market is always the centre, wherever it found room: everybody goes there. */
    public Zone zoneOf(Plot plot) {
        if (plot.inMarket()) return Zone.CENTRE;
        return zoneOf(plot.centreX(), plot.centreZ());
    }

    /** Bigger villages have dearer land: villagers / reference, within the limits. */
    public double sizeFactor() {
        double f = village.villagers().size() / (double) tuning.referenceVillagers();
        return Math.max(tuning.minSizeFactor(), Math.min(tuning.maxSizeFactor(), f));
    }

    /** What the town hall asks today for this rectangle, in cents. The zone is that of its centre. */
    public long price(int xa, int za, int xb, int zb) {
        int area = (Math.abs(xb - xa) + 1) * (Math.abs(zb - za) + 1);
        Zone zone = zoneOf((xa + xb) / 2.0, (za + zb) / 2.0);
        return Math.round(area * tuning.pricePerBlock(zone) * sizeFactor());
    }

    /** Today's value of a plot (what a bank lends against, and the base of the buy-back). */
    public long value(Plot plot) {
        return price(plot.x1(), plot.z1(), plot.x2(), plot.z2());
    }

    /** The plot as a loan's collateral, valued at today's price. */
    public Collateral collateral(Plot plot) {
        if (plot.kind() != Plot.Kind.PLOT) throw new IllegalArgumentException("A rented stall cannot back a loan");
        return new Collateral(plot.id(), value(plot));
    }

    // ---------------------------------------------------------------- plots

    /**
     * Sells a plot, paid from the company's bank account into the treasury.
     *
     * @throws IllegalArgumentException if the size is wrong, it covers other land or a house, the company owes
     *                                  the town hall or cannot pay
     */
    public Plot buy(UUID company, int xa, int za, int xb, int zb, int today) {
        int w = Math.abs(xb - xa) + 1;
        int d = Math.abs(zb - za) + 1;
        if (Math.min(w, d) < tuning.minSide() || Math.max(w, d) > tuning.maxSide()) {
            throw new IllegalArgumentException("A plot's sides must be between " + tuning.minSide() + " and "
                    + tuning.maxSide() + " blocks");
        }
        if (landTaken(xa, za, xb, zb)) {
            throw new IllegalArgumentException("That land is already taken");
        }
        for (int[] b : buildings) {
            if (Math.max(Math.min(xa, xb), b[0]) <= Math.min(Math.max(xa, xb), b[2])
                    && Math.max(Math.min(za, zb), b[1]) <= Math.min(Math.max(za, zb), b[3])) {
                throw new IllegalArgumentException("There is a villager's house or workplace on that land");
            }
        }
        if (owes(company)) throw new IllegalArgumentException("The company owes the town hall money");
        long price = price(xa, za, xb, zb);
        if (!bank.pay(company, today, Concept.of("land.entry.purchase"), price)) {
            throw new IllegalArgumentException("Not enough money in the bank");
        }
        village.addToTreasury(price);
        Plot plot = new Plot("plot:" + UUID.randomUUID(), Plot.Kind.PLOT, xa, za, xb, zb);
        plot.take(company, price, today);
        plots.add(plot);
        return plot;
    }

    /**
     * The town hall buys a plot back at {@code buyBackRate} of today's price, paid into the company's account.
     * The shop on it closes.
     *
     * @throws IllegalArgumentException if it backs a loan, or the treasury cannot pay right now
     */
    public long sellBack(UUID company, Plot plot, int today) {
        if (plot.kind() != Plot.Kind.PLOT || !company.equals(plot.holder())) {
            throw new IllegalArgumentException("Not the company's plot");
        }
        if (bank.isPledged(plot.id())) throw new IllegalArgumentException("The plot backs a loan");
        long amount = Math.round(value(plot) * tuning.buyBackRate());
        if (!village.takeFromTreasury(amount)) {
            throw new IllegalArgumentException("The treasury cannot pay that much right now");
        }
        bank.receive(company, today, Concept.of("land.entry.sale"), amount);
        billOwed(plot, today); // the tax of the days held since the last bill
        plot.release();
        return amount;
    }

    // ---------------------------------------------------------------- stalls

    /**
     * Whether land there is taken. Plots the town hall has taken back are for sale again. The square's fixed stalls
     * block land too, unless stalls go where they are wanted (the game), where only land someone holds counts.
     */
    public boolean landTaken(int xa, int za, int xb, int zb) {
        return plots.stream().anyMatch(p -> (p.holder() != null || p.inMarket() || (!stallsWhereWanted && p.kind() == Plot.Kind.STALL))
                && p.overlaps(xa, za, xb, zb));
    }

    /** In the game stalls are set up where the counter is: the fixed row of stalls of the square is not used. */
    private boolean stallsWhereWanted;

    /**
     * Switches to stalls set up where they are wanted ({@link #rentStallAt}): the square's fixed stalls nobody
     * rents are taken away and a stall nobody rents no longer blocks land. The simulator keeps the fixed row.
     */
    public void useStallsWhereWanted() {
        stallsWhereWanted = true;
        plots.removeIf(p -> p.kind() == Plot.Kind.STALL && p.holder() == null && p.bills().isEmpty());
    }

    /** The market has one more stall on this land. From the first one on, only the market's stalls are rented. */
    public Plot addMarketStall(int xa, int za, int xb, int zb) {
        Plot stall = new Plot(Plot.MARKET + id + ":" + marketStalls().size(), Plot.Kind.STALL, xa, za, xb, zb);
        plots.add(stall);
        return stall;
    }

    public List<Plot> marketStalls() {
        return plots.stream().filter(Plot::inMarket).toList();
    }

    /**
     * Gives each villager's store a stall of the market while there are any free, and takes back those of the stores
     * that are gone. They pay the rent from their till ({@code Stores}), not through the bank.
     */
    public void seatNeighbours(java.util.Collection<UUID> stores, int today) {
        for (Plot p : marketStalls()) {
            if (p.isNeighbours() && !stores.contains(p.holder())) p.release();
        }
        for (UUID store : stores) {
            if (stallOf(store).isPresent()) continue;
            marketStalls().stream().filter(p -> p.holder() == null).findFirst().ifPresent(p -> {
                p.take(store, 0, today);
                p.setNeighbours(true);
            });
        }
    }

    /** The stall a villager's store has, if it got one. */
    public Optional<Plot> stallOf(UUID store) {
        return plots.stream().filter(p -> p.isNeighbours() && store.equals(p.holder())).findFirst();
    }

    public boolean hasMarket() {
        return plots.stream().anyMatch(Plot::inMarket);
    }

    /** Stalls the square has room for today: one for every {@code villagersPerStall} villagers, at least the minimum. */
    public int stallCount() {
        if (hasMarket()) return marketStalls().size();
        return Math.max(tuning.minStalls(), village.villagers().size() / tuning.villagersPerStall());
    }

    /** Stalls nobody rents today. */
    public int freeStalls() {
        if (hasMarket()) return (int) marketStalls().stream().filter(p -> p.holder() == null).count();
        return (int) Math.max(0, stallCount() - stalls().stream().filter(p -> p.holder() != null).count());
    }

    /**
     * Rents a stall set up where the company wants it (in the game: around its counter). It must be in the centre
     * and on land nobody holds, and the square must have a stall free. In a village with a market, it has to be one of
     * the market's stalls. Rent is billed weekly from today.
     *
     * @throws IllegalArgumentException if any of that fails or the company owes the town hall
     */
    public Plot rentStallAt(UUID company, int xa, int za, int xb, int zb, int today) {
        if (owes(company)) throw new IllegalArgumentException("The company owes the town hall money");
        if (freeStalls() <= 0) throw new IllegalArgumentException("No free stall");
        if (hasMarket()) {
            Plot stall = marketStalls().stream().filter(p -> p.overlaps(xa, za, xb, zb)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Stalls are in the market"));
            if (stall.holder() != null) throw new IllegalArgumentException("That land is already taken");
            stall.take(company, 0, today);
            return stall;
        }
        if (zoneOf((xa + xb) / 2.0, (za + zb) / 2.0) != Zone.CENTRE) {
            throw new IllegalArgumentException("Stalls are in the centre");
        }
        if (landTaken(xa, za, xb, zb)) throw new IllegalArgumentException("That land is already taken");
        Plot stall = new Plot("stall:" + UUID.randomUUID(), Plot.Kind.STALL, xa, za, xb, zb);
        stall.take(company, 0, today);
        plots.add(stall);
        return stall;
    }

    /** Rents the first free stall of the square, if there is one. Rent is billed weekly from today. */
    public Optional<Plot> rentStall(UUID company, int today) {
        if (owes(company)) throw new IllegalArgumentException("The company owes the town hall money");
        Optional<Plot> free = stalls().stream().filter(p -> p.holder() == null).findFirst();
        free.ifPresent(p -> p.take(company, 0, today));
        return free;
    }

    /** The company gives up a stall: it keeps it until the end of the week already running. */
    public void leaveStall(Plot stall, int today) {
        if (stall.kind() != Plot.Kind.STALL || stall.holder() == null) return;
        int sinceStart = today - stall.heldSince();
        int weeks = sinceStart <= 0 ? 1 : (sinceStart + tuning.billingDays() - 1) / tuning.billingDays();
        stall.setLeavingDay(stall.heldSince() + weeks * tuning.billingDays());
    }

    /**
     * The company loses the land at once (the bank took its premises): what is owed so far is billed and the
     * land goes back to the town hall.
     */
    public void evict(Plot plot, int today) {
        if (plot.holder() == null) return;
        billOwed(plot, today);
        plot.release();
    }

    /** Puts one of the company's shops on its land: customers come as the zone allows. */
    public void placeShop(UUID company, Shop shop, Plot plot) {
        if (!company.equals(plot.holder())) throw new IllegalArgumentException("Not the company's land");
        if (plot.shop() != null) throw new IllegalArgumentException("There is already a shop there");
        // Moving: the shop leaves the land it stood on (a stall being left, for example).
        for (Plot p : plots) {
            if (p.shop() == shop) p.setShop(null);
        }
        plot.setShop(shop);
        shop.setPremises(true);
        shop.setReach(tuning.reach(zoneOf(plot)));
    }

    /** The shop no longer stands on any of the town hall's land (its counter was moved or broken). */
    public void removeShop(Shop shop) {
        for (Plot p : plots) {
            if (p.shop() == shop) p.setShop(null);
        }
        shop.setPremises(false);
    }

    /** The land a company holds that covers this block, if any. */
    public Optional<Plot> heldAt(UUID company, int x, int z) {
        return plots.stream().filter(p -> company.equals(p.holder()) && p.overlaps(x, z, x, z)).findFirst();
    }

    // ---------------------------------------------------------------- the bank's seizures

    /**
     * The bank seized a loan: if a plot backed it, the plot goes back to the town hall (to be sold again) and the
     * shop on it closes. Returns the plot, if there was one.
     */
    public Optional<Plot> onSeizure(Loan loan, int today, List<TownHallNotice> notices) {
        if (!loan.isSecured()) return Optional.empty();
        Optional<Plot> plot = plot(loan.collateral().id());
        plot.ifPresent(p -> {
            if (p.holder() == null) return;
            UUID company = p.holder();
            billOwed(p, today);
            p.release();
            notices.add(new TownHallNotice(today, TownHallNotice.Kind.SEIZED_BY_BANK, company, p.id(), 0));
        });
        return plot;
    }

    // ---------------------------------------------------------------- the morning

    /** After the bank's dawn: collects what was paid, deals with what failed, bills rent and tax. */
    public List<TownHallNotice> morning(int today) {
        List<TownHallNotice> notices = new ArrayList<>();
        for (Plot p : plots) {
            for (Bill b : p.bills()) {
                if (seenBills.contains(b)) continue;
                if (b.status() == Bill.Status.PAID) {
                    seenBills.add(b);
                    village.addToTreasury(b.amountDue());
                    notices.add(new TownHallNotice(today, TownHallNotice.Kind.PAID, b.payer(), p.id(), b.amountDue()));
                } else if (b.status() == Bill.Status.FAILED) {
                    seenBills.add(b);
                    failed(p, b, today, notices);
                }
            }
            if (p.holder() == null || p.isNeighbours()) continue;
            int held = today - p.heldSince();
            if (held > 0 && held % tuning.billingDays() == 0) bill(p, today, tuning.billingDays(), notices);
            if (p.kind() == Plot.Kind.STALL && p.leavingDay() >= 0 && today >= p.leavingDay()) {
                notices.add(new TownHallNotice(today, TownHallNotice.Kind.STALL_LEFT, p.holder(), p.id(), 0));
                p.release();
            }
        }
        for (Bill b : otherBills) {
            if (b.status() == Bill.Status.PAID && seenBills.add(b)) village.addToTreasury(b.amountDue());
        }
        clearRegister(today, notices);
        return notices;
    }

    /** Everything the town hall keeps, to save: its land, the other bills it collects, its register listings. */
    public io.github.marcbalastegui.busybusiness.core.save.TownHallState snapshot() {
        return new io.github.marcbalastegui.busybusiness.core.save.TownHallState(
                otherBills.stream().map(Bill::id).toList(),
                seenBills.stream().map(Bill::id).sorted().toList(),
                listedSettledSince.entrySet().stream().map(e -> new io.github.marcbalastegui.busybusiness.core.save
                        .BankState.ListedState(e.getKey(), e.getValue())).toList(),
                plots.stream().map(p -> new io.github.marcbalastegui.busybusiness.core.save.TownHallState.PlotState(
                        p.id(), p.kind().name(), p.x1(), p.z1(), p.x2(), p.z2(), p.holder(), p.purchasePrice(),
                        p.heldSince(), p.leavingDay(), p.failedTaxBills(), p.shop() == null ? null : p.shop().id(), p.isNeighbours(),
                        p.bills().stream().map(Bill::id).toList())).toList());
    }

    /**
     * Puts back what {@link #snapshot()} saved, replacing the town hall's land. The bills are found in the bank
     * (restore the bank first) and the shops by id.
     */
    public void restore(io.github.marcbalastegui.busybusiness.core.save.TownHallState s,
                        java.util.function.Function<UUID, Shop> shopById) {
        otherBills.clear();
        listedSettledSince.clear();
        seenBills.clear();
        for (UUID id : s.otherBills()) bank.bill(id).ifPresent(otherBills::add);
        for (UUID id : s.collectedBills()) bank.bill(id).ifPresent(seenBills::add);
        s.listed().forEach(l -> listedSettledSince.put(l.client(), l.settledSince()));
        if (s.plots() == null) return; // saved before the land came into the game: keep the default stalls
        plots.clear();
        for (var ps : s.plots()) {
            Plot p = new Plot(ps.id(), Plot.Kind.valueOf(ps.kind()), ps.x1(), ps.z1(), ps.x2(), ps.z2());
            if (ps.holder() != null) p.take(ps.holder(), ps.purchasePrice(), ps.heldSince());
            p.setNeighbours(ps.neighbour());
            p.setLeavingDay(ps.leavingDay());
            p.restoreFailedTax(ps.failedTaxBills());
            ps.bills().forEach(id -> bank.bill(id).ifPresent(p::addBill));
            if (ps.shop() != null) {
                Shop shop = shopById.apply(ps.shop());
                if (shop != null) p.setShop(shop);
            }
            plots.add(p);
        }
    }

    /**
     * Whether the company owes the town hall money: a failed rent or tax bill on land it still holds, or a failed
     * licence fee or grant repayment.
     */
    public boolean owes(UUID company) {
        return heldBy(company).stream().flatMap(p -> p.bills().stream())
                .anyMatch(b -> b.status() == Bill.Status.FAILED)
                || otherBills.stream().anyMatch(b -> b.payer().equals(company) && b.status() == Bill.Status.FAILED);
    }

    /**
     * A bill the town hall collects for something else than land (a licence, a grant given back): when the bank
     * pays it the money goes to the treasury, and while it is failed the company owes the town hall.
     */
    public Bill billFor(UUID company, Concept concept, long amount, int dueDay) {
        Bill bill = bank.addBill(company, source(), concept, amount, dueDay);
        otherBills.add(bill);
        return bill;
    }

    private void failed(Plot p, Bill b, int today, List<TownHallNotice> notices) {
        UUID company = b.payer();
        if (!company.equals(p.holder())) return; // land already lost: nothing more to take
        if (p.kind() == Plot.Kind.STALL) {
            notices.add(new TownHallNotice(today, TownHallNotice.Kind.STALL_LOST, company, p.id(), b.amountDue()));
            p.release();
            return;
        }
        int failures = p.countFailedTax();
        if (failures >= tuning.reclaimAt()) {
            notices.add(new TownHallNotice(today, TownHallNotice.Kind.RECLAIMED, company, p.id(), b.amountDue()));
            p.release();
        } else if (failures >= tuning.registerAt()) {
            if (!registry.isListedBy(company, source())) registry.list(company, source(), square, today);
            listedSettledSince.put(company, -1);
            notices.add(new TownHallNotice(today, TownHallNotice.Kind.REGISTERED, company, p.id(), b.amountDue()));
        } else if (failures >= tuning.warnAt()) {
            notices.add(new TownHallNotice(today, TownHallNotice.Kind.TAX_WARNING, company, p.id(), b.amountDue()));
        }
    }

    /** Rent or tax for {@code days} days, billed for tomorrow. */
    private void bill(Plot p, int today, int days, List<TownHallNotice> notices) {
        long amount = amountFor(p, days);
        if (amount <= 0) return;
        Concept concept = Concept.of(p.kind() == Plot.Kind.STALL ? "land.entry.rent" : "land.entry.tax");
        Bill bill = bank.addBill(p.holder(), source(), concept, amount, today + 1);
        p.addBill(bill);
        if (notices != null) {
            notices.add(new TownHallNotice(today, TownHallNotice.Kind.BILLED, p.holder(), p.id(), amount));
        }
    }

    /** Before land changes hands: the days since the last bill, pro rata. */
    private void billOwed(Plot p, int today) {
        int held = today - p.heldSince();
        int days = held % tuning.billingDays();
        if (held > 0 && days > 0) bill(p, today, days, null);
    }

    private long amountFor(Plot p, int days) {
        double weekly = p.kind() == Plot.Kind.STALL ? tuning.stallRent()
                : p.purchasePrice() * tuning.weeklyTaxRate();
        return Math.round(weekly * days / tuning.billingDays());
    }

    /** A company comes off the town hall's listing some days after it owes nothing. */
    private void clearRegister(int today, List<TownHallNotice> notices) {
        for (var it = listedSettledSince.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            if (owes(entry.getKey())) {
                entry.setValue(-1);
                continue;
            }
            if (entry.getValue() < 0) entry.setValue(today);
            if (today - entry.getValue() >= tuning.registerClearDays()) {
                registry.clear(entry.getKey(), source(), square, today);
                notices.add(new TownHallNotice(today, TownHallNotice.Kind.REGISTER_CLEARED, entry.getKey(), null, 0));
                it.remove();
            }
        }
    }
}
