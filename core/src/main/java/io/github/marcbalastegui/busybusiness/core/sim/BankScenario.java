package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.bank.Bank;
import io.github.marcbalastegui.busybusiness.core.bank.BankTuning;
import io.github.marcbalastegui.busybusiness.core.bank.Bill;
import io.github.marcbalastegui.busybusiness.core.bank.Concept;
import io.github.marcbalastegui.busybusiness.core.bank.CreditRating;
import io.github.marcbalastegui.busybusiness.core.bank.DefaulterRegistry;
import io.github.marcbalastegui.busybusiness.core.bank.Loan;
import io.github.marcbalastegui.busybusiness.core.bank.Location;
import io.github.marcbalastegui.busybusiness.core.bank.Notice;
import io.github.marcbalastegui.busybusiness.core.cashbook.CashBook;
import io.github.marcbalastegui.busybusiness.core.cashbook.DayInputs;
import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyContract;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyNotice;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyTuning;
import io.github.marcbalastegui.busybusiness.core.supply.Suppliers;
import io.github.marcbalastegui.busybusiness.core.village.Village;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * A bakery that pays its way through the bank: it starts with a grant, takes an unsecured loan,
 * buys its bread from the village farmers on supply contracts (billed weekly by direct debit),
 * pays rent weekly, and the day's takings go to the bank every evening (as if it had a collector).
 * If the bank seizes the premises, the bakery closes.
 * ALL FIGURES PROVISIONAL (rent in particular has no decided value yet).
 */
public final class BankScenario {
    /** One week of the business. */
    public record WeekResult(int week, int received, int sold, long takings, long balance, int overdueBills,
                             CreditRating rating, List<String> events) {}

    /**
     * @param canBorrowUnsecured whether the bank would still lend without collateral on the last day
     */
    public record Result(String name, List<WeekResult> weeks, Loan loan, int seizedDay, int failedBills,
                         long finalBalance, int missedDeliveries, boolean canBorrowUnsecured, CashBook book) {
        public boolean seized() { return seizedDay > 0; }
    }

    private final String name;
    private double priceFactor = 1.0;
    private int days = 60;
    private long seed = 42;
    private int dailyDelivery = 14;
    private long weeklyRent = Money.emeralds(5);
    private long grant = Money.emeralds(20);
    private long loanAmount = Money.emeralds(30);
    private int loanWeeks = 8;
    private Double farmerReliability = null;
    private boolean accountant = true;

    public BankScenario(String name) { this.name = name; }

    public BankScenario priceFactor(double factor) { this.priceFactor = factor; return this; }
    public BankScenario days(int days) { this.days = days; return this; }
    public BankScenario seed(long seed) { this.seed = seed; return this; }
    public BankScenario dailyDelivery(int units) { this.dailyDelivery = units; return this; }
    /** Whether the company's cash book is kept by an accountant (default yes). */
    public BankScenario accountant(boolean accountant) { this.accountant = accountant; return this; }
    /** Force every farmer's reliability (null keeps each one's own). */
    public BankScenario farmerReliability(double value) { this.farmerReliability = value; return this; }
    public BankScenario weeklyRent(long cents) { this.weeklyRent = cents; return this; }
    public BankScenario loan(long cents, int weeks) { this.loanAmount = cents; this.loanWeeks = weeks; return this; }

    public Result run(Catalog catalog, Tuning tuning, BankTuning bankTuning) {
        return run(catalog, tuning, bankTuning, SupplyTuning.defaults());
    }

    public Result run(Catalog catalog, Tuning tuning, BankTuning bankTuning, SupplyTuning supplyTuning) {
        Random random = new Random(seed);
        Village village = Scenario.buildVillage(catalog, tuning, random, Scenario.defaultPopulation());
        int villagers = village.villagers().size();

        String bread = Scenario.BREAD;
        long base = catalog.good(bread).baseValue();
        Shop shop = new Shop("Panadería de prueba", "food");
        shop.setPrice(bread, Math.max(1, Math.round(base * priceFactor)));
        village.addShop(shop);

        DefaulterRegistry registry = new DefaulterRegistry(bankTuning.registerBlocksPerDay());
        Bank bank = new Bank(new UUID(0, 1), "Banco de la aldea", new Location(0, 0), bankTuning, registry);
        UUID company = new UUID(0, 2);
        bank.openAccount(company);
        bank.deposit(company, 0, grant);
        Loan loan = bank.takeLoan(company, loanAmount, loanWeeks, villagers, null, 0);

        // Supply contracts with the farmers, as many as needed for the daily delivery.
        Suppliers suppliers = new Suppliers(village, catalog, bank, registry, new Location(0, 0), supplyTuning);
        int contractWeeks = (days + 6) / 7;
        double stillNeeded = dailyDelivery;
        for (UUID farmer : suppliers.producersOf(bread)) {
            if (stillNeeded < Suppliers.MIN_DAILY_UNITS) break;
            if (farmerReliability != null) suppliers.setReliability(farmer, farmerReliability);
            double units = Math.min(stillNeeded, suppliers.freeCapacity(farmer, bread));
            suppliers.sign(company, shop, farmer, bread, units, contractWeeks, 0);
            stillNeeded -= units;
        }
        if (stillNeeded >= Suppliers.MIN_DAILY_UNITS) throw new IllegalStateException("The farmers cannot supply " + dailyDelivery + " a day");

        CashBook book = new CashBook(company, 1);
        book.setAccountant(accountant);

        List<WeekResult> weeks = new ArrayList<>();
        List<String> weekEvents = new ArrayList<>();
        int weekSold = 0;
        int weekReceived = 0;
        long weekTakings = 0;
        int seizedDay = -1;

        for (int d = 1; d <= days; d++) {
            List<Notice> bankNotices = bank.startDay(d);
            for (Notice n : bankNotices) {
                weekEvents.add(n.kind().name());
                if (n.kind() == Notice.Kind.SEIZURE && seizedDay < 0) {
                    seizedDay = d;
                    for (SupplyContract c : suppliers.contracts()) suppliers.giveNotice(c, d);
                }
            }
            boolean open = seizedDay < 0;
            shop.setClosedForHolidays(!open); // seized premises: the bakery is closed for good
            int before = shop.stockOf(bread);
            List<SupplyNotice> supplyNotices = suppliers.morning(d, random);
            for (SupplyNotice n : supplyNotices) {
                if (n.kind() != SupplyNotice.Kind.BILLED && n.kind() != SupplyNotice.Kind.PAID
                        && n.kind() != SupplyNotice.Kind.DELIVERED) {
                    weekEvents.add("prov:" + n.kind().name());
                }
            }
            weekReceived += shop.stockOf(bread) - before;

            village.simulateDay(random);
            var page = shop.closeDay();
            weekSold += page.totalUnitsSold();
            weekTakings += page.totalRevenue();
            long till = shop.emptyTill();
            if (till > 0) bank.deposit(company, d, till);
            book.writeDay(DayInputs.collect(d, village, java.util.Map.of(shop, page), bank, company, suppliers,
                    bankNotices, supplyNotices));

            if (open && d % 7 == 0) {
                bank.addBill(company, "townhall", Concept.of("bank.entry.rent"), weeklyRent, d + 1);
            }
            if (d % 7 == 0 || d == days) {
                int overdue = (int) bank.bills().stream().filter(b -> b.status() == Bill.Status.OVERDUE).count();
                weeks.add(new WeekResult((d + 6) / 7, weekReceived, weekSold, weekTakings,
                        bank.account(company).orElseThrow().balance(), overdue, bank.rating(company, d),
                        summarize(weekEvents)));
                weekEvents.clear();
                weekSold = 0;
                weekReceived = 0;
                weekTakings = 0;
            }
        }
        int failed = (int) bank.bills().stream().filter(b -> b.status() == Bill.Status.FAILED).count();
        int missed = (int) Math.round(suppliers.contracts().stream().mapToDouble(SupplyContract::missed).sum());
        boolean canBorrow = bank.offer(company, villagers, null, days).isPresent();
        return new Result(name, weeks, loan, seizedDay, failed, bank.account(company).orElseThrow().balance(),
                missed, canBorrow, book);
    }

    /** "A, A, B" becomes "2xA, B" so a week of events fits on one line. */
    private static List<String> summarize(List<String> events) {
        var counts = new java.util.LinkedHashMap<String, Integer>();
        for (String e : events) counts.merge(e, 1, Integer::sum);
        List<String> out = new ArrayList<>();
        counts.forEach((e, n) -> out.add(n > 1 ? n + "x" + e : e));
        return out;
    }
}
