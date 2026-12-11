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
import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.village.Village;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * A bakery that pays its way through the bank: it starts with a grant, takes an unsecured loan,
 * pays rent and its supplier by direct debit every week, and the day's takings go to the bank
 * every evening (as if it had a collector). If the bank seizes the premises, the bakery closes.
 * ALL FIGURES PROVISIONAL (rent in particular has no decided value yet).
 */
public final class BankScenario {
    /** One week of the business. */
    public record WeekResult(int week, int sold, long takings, long balance, int overdueBills,
                             CreditRating rating, List<Notice.Kind> notices) {}

    public record Result(String name, List<WeekResult> weeks, Loan loan, int seizedDay, int failedBills,
                         long finalBalance) {
        public boolean seized() { return seizedDay > 0; }
    }

    private final String name;
    private double priceFactor = 1.0;
    private int days = 60;
    private long seed = 42;
    private int dailyDelivery = 20;
    private double costFactor = 0.6;
    private long weeklyRent = Money.emeralds(5);
    private long grant = Money.emeralds(20);
    private long loanAmount = Money.emeralds(30);
    private int loanWeeks = 8;

    public BankScenario(String name) { this.name = name; }

    public BankScenario priceFactor(double factor) { this.priceFactor = factor; return this; }
    public BankScenario days(int days) { this.days = days; return this; }
    public BankScenario seed(long seed) { this.seed = seed; return this; }
    public BankScenario dailyDelivery(int units) { this.dailyDelivery = units; return this; }
    public BankScenario weeklyRent(long cents) { this.weeklyRent = cents; return this; }
    public BankScenario loan(long cents, int weeks) { this.loanAmount = cents; this.loanWeeks = weeks; return this; }

    public Result run(Catalog catalog, Tuning tuning, BankTuning bankTuning) {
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

        long supplierWeek = Math.round(7L * dailyDelivery * base * costFactor);
        List<WeekResult> weeks = new ArrayList<>();
        List<Notice.Kind> weekNotices = new ArrayList<>();
        int weekSold = 0;
        long weekTakings = 0;
        int seizedDay = -1;

        for (int d = 1; d <= days; d++) {
            for (Notice n : bank.startDay(d)) {
                weekNotices.add(n.kind());
                if (n.kind() == Notice.Kind.SEIZURE && seizedDay < 0) seizedDay = d;
            }
            boolean open = seizedDay < 0;
            shop.setClosedForHolidays(!open); // seized premises: the bakery is closed for good
            if (open) shop.stock(bread, dailyDelivery);

            village.simulateDay(random);
            var page = shop.closeDay();
            weekSold += page.totalUnitsSold();
            weekTakings += page.totalRevenue();
            long till = shop.emptyTill();
            if (till > 0) bank.deposit(company, d, till);

            if (open && d % 7 == 0) {
                bank.addBill(company, "supplier:miller", Concept.of("bank.entry.supplier"), supplierWeek, d + 1);
                bank.addBill(company, "townhall", Concept.of("bank.entry.rent"), weeklyRent, d + 1);
            }
            if (d % 7 == 0 || d == days) {
                int overdue = (int) bank.bills().stream().filter(b -> b.status() == Bill.Status.OVERDUE).count();
                weeks.add(new WeekResult((d + 6) / 7, weekSold, weekTakings,
                        bank.account(company).orElseThrow().balance(), overdue, bank.rating(company, d),
                        List.copyOf(weekNotices)));
                weekNotices.clear();
                weekSold = 0;
                weekTakings = 0;
            }
        }
        int failed = (int) bank.bills().stream().filter(b -> b.status() == Bill.Status.FAILED).count();
        return new Result(name, weeks, loan, seizedDay, failed, bank.account(company).orElseThrow().balance());
    }
}
