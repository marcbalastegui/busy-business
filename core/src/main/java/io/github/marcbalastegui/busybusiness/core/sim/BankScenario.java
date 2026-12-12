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
import io.github.marcbalastegui.busybusiness.core.company.Agency;
import io.github.marcbalastegui.busybusiness.core.company.AgencyNotice;
import io.github.marcbalastegui.busybusiness.core.company.Company;
import io.github.marcbalastegui.busybusiness.core.company.CompanyRegistry;
import io.github.marcbalastegui.busybusiness.core.company.CompanyTuning;
import io.github.marcbalastegui.busybusiness.core.company.Paper;
import io.github.marcbalastegui.busybusiness.core.land.LandTuning;
import io.github.marcbalastegui.busybusiness.core.land.Plot;
import io.github.marcbalastegui.busybusiness.core.land.TownHall;
import io.github.marcbalastegui.busybusiness.core.land.TownHallNotice;
import io.github.marcbalastegui.busybusiness.core.staff.Employee;
import io.github.marcbalastegui.busybusiness.core.staff.Role;
import io.github.marcbalastegui.busybusiness.core.staff.Staff;
import io.github.marcbalastegui.busybusiness.core.staff.StaffNotice;
import io.github.marcbalastegui.busybusiness.core.staff.StaffTuning;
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
 * stands on a stall rented from the town hall (or on a plot it bought), and pays rent or land tax weekly.
 * By default the player minds the counter all day and takes the takings to the bank every
 * evening; the staff options leave the player away and hire employees instead (DESIGN.md 4.10).
 * If the bank seizes the premises, the bakery closes.
 * ALL FIGURES PROVISIONAL (rent in particular has no decided value yet).
 */
public final class BankScenario {
    /** One week of the business. */
    public record WeekResult(int week, int received, int sold, long takings, long balance, int overdueBills,
                             CreditRating rating, List<String> events) {}

    /**
     * @param canBorrowUnsecured whether the bank would still lend without collateral on the last day
     * @param wagesPaid          wages the bank paid to employees
     * @param robberies          trips on which the collector was robbed
     * @param robbed             money lost to robberies
     * @param tillLeft           money still in the till at the end (never taken to the bank)
     * @param totalSold          units sold over the whole run
     */
    public record Result(String name, List<WeekResult> weeks, Loan loan, int seizedDay, int failedBills,
                         long finalBalance, int missedDeliveries, boolean canBorrowUnsecured, CashBook book,
                         long wagesPaid, int robberies, long robbed, long tillLeft, int totalSold,
                         Loan mortgage, long landPrice, long landCosts, int premisesLostDay, long treasuryIn,
                         int boughtDay, Company company, long agencyCosts, long grantReturned, long owedAtEnd) {
        /**
         * The balance minus what is owed on the last day (open bills, goods and wages not billed yet): compares runs
         * whose weekly bills fall on different days.
         */
        public long netAtEnd() { return finalBalance - owedAtEnd; }
        /** Whether the bakery lost its stall or plot (to the town hall or the bank), whatever the reason. */
        public boolean lostPremises() { return premisesLostDay > 0; }
        public boolean seized() { return seizedDay > 0; }
    }

    /** Where the bakery stands. */
    public enum Premises {
        /** A stall in the square, rented from the town hall. */
        STALL,
        /** An 8x8 plot bought in the centre. */
        CENTRE,
        /** An 8x8 plot bought in the outskirts: cheaper, fewer customers. */
        OUTSKIRTS
    }

    private final String name;
    private double priceFactor = 1.0;
    private int days = 60;
    private long seed = 42;
    private int dailyDelivery = 14;
    private long grant = Money.emeralds(20);
    private long loanAmount = Money.emeralds(30);
    private int loanWeeks = 8;
    private Double farmerReliability = null;
    private boolean accountant = true;
    private double playerPresence = 1.0;
    private int playerDepositsEvery = 1;
    private boolean hireAssistant;
    private int collectorInterval;
    private boolean hireAccountant;
    private int bankDistance;
    private Premises premises = Premises.STALL;
    private boolean mortgage;
    private int playerTakesEverythingFrom;
    private long buyCentreCushion = -1;
    private Agency.Kind agencyKind;
    private int closesOnDay = -1;
    private boolean toolsToo;

    public BankScenario(String name) { this.name = name; }

    public BankScenario priceFactor(double factor) { this.priceFactor = factor; return this; }
    public BankScenario days(int days) { this.days = days; return this; }
    public BankScenario seed(long seed) { this.seed = seed; return this; }
    public BankScenario dailyDelivery(int units) { this.dailyDelivery = units; return this; }
    /** Whether the company's cash book is kept by an accountant (default yes). */
    public BankScenario accountant(boolean accountant) { this.accountant = accountant; return this; }
    /** Share of each day the player is at the counter (default 1: always). */
    public BankScenario playerPresence(double share) { this.playerPresence = share; return this; }
    /** The player takes the till to the bank every this many days (0: never; default 1). */
    public BankScenario playerDepositsEvery(int days) { this.playerDepositsEvery = days; return this; }
    /** Hire a shop assistant on day 0. */
    public BankScenario withAssistant() { this.hireAssistant = true; return this; }
    /** Hire a collector on day 0 who goes to the bank every this many days. */
    public BankScenario withCollector(int intervalDays) { this.collectorInterval = intervalDays; return this; }
    /** Hire an accountant on day 0 (the book starts plain and the accountant turns it to full). */
    public BankScenario withAccountant() { this.hireAccountant = true; this.accountant = false; return this; }
    /** Blocks between the bakery and the bank (default 0). */
    public BankScenario bankDistance(int blocks) { this.bankDistance = blocks; return this; }
    /** Force every farmer's reliability (null keeps each one's own). */
    public BankScenario farmerReliability(double value) { this.farmerReliability = value; return this; }
    /** Where the bakery stands (default: a rented stall). */
    public BankScenario premises(Premises premises) { this.premises = premises; return this; }
    /** After buying the plot, borrow against it as much as the bank offers, over 26 weeks. */
    public BankScenario mortgage() { this.mortgage = true; return this; }
    /**
     * Start on the stall and buy the 8x8 centre plot, paying cash, as soon as the account holds its price plus
     * this cushion (to keep paying the suppliers). The shop moves; the stall is left.
     */
    public BankScenario buyCentreWhenAffordable(long cushion) { this.buyCentreCushion = cushion; return this; }
    /**
     * Go through the agency (or the town hall acting as one): register the company, get the grant from the
     * treasury, rent the stall and sign the contracts as papers with commission, and pay the licence fee.
     * Without this option the scenario starts with the grant in the bank and does everything itself.
     */
    public BankScenario agency(Agency.Kind kind) { this.agencyKind = kind; return this; }
    /** On this day the player gives up the stall (it keeps it until the end of the week already paid). */
    public BankScenario closesOnDay(int day) { this.closesOnDay = day; return this; }
    /** Also license the tools sector and sell hoes from the toolsmith (only with an agency). */
    public BankScenario toolsToo() { this.toolsToo = true; return this; }
    /** From this day on, every evening the player takes everything out of the bank (bills start failing). */
    public BankScenario playerTakesEverythingFrom(int day) { this.playerTakesEverythingFrom = day; return this; }
    public BankScenario loan(long cents, int weeks) { this.loanAmount = cents; this.loanWeeks = weeks; return this; }

    public Result run(Catalog catalog, Tuning tuning, BankTuning bankTuning) {
        return run(catalog, tuning, bankTuning, SupplyTuning.defaults());
    }

    public Result run(Catalog catalog, Tuning tuning, BankTuning bankTuning, SupplyTuning supplyTuning) {
        return run(catalog, tuning, bankTuning, supplyTuning, StaffTuning.defaults());
    }

    public Result run(Catalog catalog, Tuning tuning, BankTuning bankTuning, SupplyTuning supplyTuning,
                      StaffTuning staffTuning) {
        return run(catalog, tuning, bankTuning, supplyTuning, staffTuning, LandTuning.defaults());
    }

    public Result run(Catalog catalog, Tuning tuning, BankTuning bankTuning, SupplyTuning supplyTuning,
                      StaffTuning staffTuning, LandTuning landTuning) {
        return run(catalog, tuning, bankTuning, supplyTuning, staffTuning, landTuning, CompanyTuning.defaults());
    }

    public Result run(Catalog catalog, Tuning tuning, BankTuning bankTuning, SupplyTuning supplyTuning,
                      StaffTuning staffTuning, LandTuning landTuning, CompanyTuning companyTuning) {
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
        // The town hall (the square is at 0,0, next to the bank), the producers and the staff.
        TownHall townHall = new TownHall(new UUID(0, 3), village, bank, registry, new Location(0, 0), landTuning);
        Suppliers suppliers = new Suppliers(village, catalog, bank, registry, new Location(0, 0), supplyTuning);
        Staff staff = new Staff(village, bank, staffTuning);
        List<UUID> hirable = new ArrayList<>(staff.hirable());

        Agency agency = null;
        Company firm = null;
        UUID company;
        if (agencyKind != null) {
            UUID agent = hirable.remove(hirable.size() - 1); // the agency's clerk
            agency = new Agency(agencyKind, agent, village, catalog, bank, townHall, suppliers, staff,
                    new CompanyRegistry(), companyTuning);
            firm = agency.register(new UUID(0, 9), "Panadería de prueba", "food", 0);
            company = firm.id();
            bank.openAccount(company);
            agency.registerShop(firm, shop);
            shop.setPremises(false); // until the stall paper is done
        } else {
            company = new UUID(0, 2);
            bank.openAccount(company);
            bank.deposit(company, 0, grant);
        }
        long canBorrow0 = bank.offer(company, villagers, null, 0).map(o -> o.maxAmount()).orElse(0L);
        Loan loan = bank.takeLoan(company, Math.min(loanAmount, canBorrow0), loanWeeks, villagers, null, 0);

        long treasuryBefore = village.treasury();
        int boughtDay = -1;
        Plot premisesPlot = null;
        Paper stallPaper = null;
        if (agency != null) {
            if (premises != Premises.STALL) throw new IllegalStateException("Through the agency, only a stall");
            stallPaper = agency.rentStall(firm, 0);
        } else {
            premisesPlot = switch (premises) {
                case STALL -> townHall.rentStall(company, 0).orElseThrow();
                case CENTRE -> townHall.buy(company, 10, 10, 17, 17, 0);
                case OUTSKIRTS -> townHall.buy(company, 80, 80, 87, 87, 0);
            };
        }
        if (stallPaper != null && stallPaper.status() == Paper.Status.DONE) {
            premisesPlot = Agency.plotOf(stallPaper).orElseThrow();
        }
        if (premisesPlot != null) townHall.placeShop(company, shop, premisesPlot);
        long landPrice = premisesPlot == null ? 0 : premisesPlot.purchasePrice();
        long landIn = village.treasury() - treasuryBefore;
        Loan mortgageLoan = null;
        if (mortgage) {
            var collateral = townHall.collateral(premisesPlot);
            var offer = bank.offer(company, villagers, collateral, 0).orElseThrow();
            mortgageLoan = bank.takeLoan(company, offer.maxAmount(), Math.min(26, offer.maxWeeks()), villagers,
                    collateral, 0);
        }
        int premisesLostDay = -1;

        // Supply contracts with the farmers, as many as needed for the daily delivery.
        int contractWeeks = (days + 6) / 7;
        double stillNeeded = dailyDelivery;
        for (UUID farmer : suppliers.producersOf(bread)) {
            if (stillNeeded < Suppliers.MIN_DAILY_UNITS) break;
            if (farmerReliability != null) suppliers.setReliability(farmer, farmerReliability);
            double units = Math.min(stillNeeded, suppliers.freeCapacity(farmer, bread));
            if (agency != null) agency.signContract(firm, shop, farmer, bread, units, contractWeeks, 0);
            else suppliers.sign(company, shop, farmer, bread, units, contractWeeks, 0);
            stillNeeded -= units;
        }
        if (stillNeeded >= Suppliers.MIN_DAILY_UNITS) throw new IllegalStateException("The farmers cannot supply " + dailyDelivery + " a day");

        if (toolsToo) {
            if (agency == null) throw new IllegalStateException("A second sector needs the agency");
            String hoe = "minecraft:iron_hoe";
            agency.addSector(firm, "tools", 0);
            shop.setPrice(hoe, Math.round(catalog.good(hoe).baseValue() * priceFactor));
            // The village's farmers wear out about a hoe every 4 days: one smith, a hoe every 4 days.
            agency.signContract(firm, shop, suppliers.producersOf(hoe).get(0), hoe, 0.25, contractWeeks, 0);
        }

        CashBook book = new CashBook(company, 1);
        book.setAccountant(accountant);

        staff.registerShop(company, shop, new Location(bankDistance, 0));
        staff.registerBook(book);
        shop.setPlayerPresence(playerPresence);
        if (hireAssistant) {
            staff.hire(company, hirable.remove(0), Role.SHOP_ASSISTANT, shop, staffTuning.assistantWage(), 0);
        }
        if (collectorInterval > 0) {
            Employee c = staff.hire(company, hirable.remove(0), Role.COLLECTOR, null,
                    staffTuning.collectorWagePerTrip(), 0);
            staff.setCollectorInterval(c, collectorInterval);
        }
        if (hireAccountant) {
            staff.hire(company, hirable.remove(0), Role.ACCOUNTANT, null, staffTuning.accountantWage(), 0);
        }
        int robberies = 0;
        long robbed = 0;
        int totalSold = 0;

        List<WeekResult> weeks = new ArrayList<>();
        List<String> weekEvents = new ArrayList<>();
        int weekSold = 0;
        int weekReceived = 0;
        long weekTakings = 0;
        int seizedDay = -1;

        for (int d = 1; d <= days; d++) {
            List<StaffNotice> staffNotices = new ArrayList<>(staff.collectorRounds(d, random));
            List<Notice> bankNotices = bank.startDay(d);
            List<TownHallNotice> townNotices = new ArrayList<>();
            for (Notice n : bankNotices) {
                weekEvents.add(n.kind().name());
                if (n.kind() == Notice.Kind.SEIZURE && seizedDay < 0) {
                    seizedDay = d;
                    Loan seized = bank.loans().stream().filter(l -> l.id().equals(n.refId())).findFirst().orElseThrow();
                    // A mortgage takes the plot; an unsecured loan takes the premises, whatever they are.
                    if (townHall.onSeizure(seized, d, townNotices).isEmpty() && premisesPlot != null
                            && premisesPlot.holder() != null) {
                        townHall.evict(premisesPlot, d);
                    }
                }
            }
            List<AgencyNotice> agencyNotices = agency == null ? List.of() : agency.morning(d);
            if (premisesPlot == null && stallPaper != null && stallPaper.status() == Paper.Status.DONE) {
                premisesPlot = Agency.plotOf(stallPaper).orElseThrow();
                townHall.placeShop(company, shop, premisesPlot);
            }
            for (AgencyNotice n : agencyNotices) {
                if (n.worthNoting() && n.kind() != AgencyNotice.Kind.PAPER_DONE) weekEvents.add("gest:" + n.kind().name());
            }
            if (d == closesOnDay && premisesPlot != null) townHall.leaveStall(premisesPlot, d);
            townNotices.addAll(townHall.morning(d));
            for (TownHallNotice n : townNotices) {
                if (n.kind() != TownHallNotice.Kind.BILLED && n.kind() != TownHallNotice.Kind.PAID) {
                    weekEvents.add("ayto:" + n.kind().name());
                }
            }
            if (!shop.hasPremises() && premisesLostDay < 0 && premisesPlot != null) {
                premisesLostDay = d;
                for (SupplyContract c : suppliers.contracts()) suppliers.giveNotice(c, d);
            }
            int before = shop.stockOf(bread);
            List<SupplyNotice> supplyNotices = suppliers.morning(d, random);
            for (SupplyNotice n : supplyNotices) {
                if (n.kind() != SupplyNotice.Kind.BILLED && n.kind() != SupplyNotice.Kind.PAID
                        && n.kind() != SupplyNotice.Kind.DELIVERED) {
                    weekEvents.add("prov:" + n.kind().name());
                }
            }
            weekReceived += shop.stockOf(bread) - before;
            staffNotices.addAll(staff.settle(d));
            for (StaffNotice n : staffNotices) {
                if (n.kind() == StaffNotice.Kind.ROBBED) {
                    robberies++;
                    robbed += n.amount();
                }
                if (n.kind() == StaffNotice.Kind.ROBBED || n.kind() == StaffNotice.Kind.QUIT_UNPAID) {
                    weekEvents.add("empl:" + n.kind().name());
                }
            }

            village.simulateDay(random);
            var page = shop.closeDay();
            weekSold += page.totalUnitsSold();
            totalSold += page.totalUnitsSold();
            weekTakings += page.totalRevenue();
            if (playerDepositsEvery > 0 && d % playerDepositsEvery == 0) {
                long till = shop.emptyTill();
                if (till > 0) bank.deposit(company, d, till);
            }
            if (buyCentreCushion >= 0 && premisesPlot != null && premisesPlot.kind() == Plot.Kind.STALL && shop.hasPremises()
                    && bank.account(company).orElseThrow().balance()
                    >= townHall.price(10, 10, 17, 17) + buyCentreCushion) {
                Plot stall = premisesPlot;
                premisesPlot = townHall.buy(company, 10, 10, 17, 17, d);
                townHall.placeShop(company, shop, premisesPlot);
                townHall.leaveStall(stall, d);
                landPrice = premisesPlot.purchasePrice();
                boughtDay = d;
                weekEvents.add("ayto:BOUGHT");
            }
            if (playerTakesEverythingFrom > 0 && d >= playerTakesEverythingFrom) {
                long all = bank.account(company).orElseThrow().balance();
                if (all > 0) bank.withdraw(company, d, all);
            }
            book.writeDay(DayInputs.collect(d, village, java.util.Map.of(shop, page), bank, company, suppliers,
                    bankNotices, supplyNotices, staffNotices, townNotices,
                    agencyNotices.stream().filter(AgencyNotice::worthNoting).map(AgencyNotice::toConcept).toList()));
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
        long wages = bank.bills().stream()
                .filter(b -> b.status() == Bill.Status.PAID && b.payee().startsWith("employee:"))
                .mapToLong(Bill::amount).sum();
        return new Result(name, weeks, loan, seizedDay, failed, bank.account(company).orElseThrow().balance(),
                missed, canBorrow, book, wages, robberies, robbed, shop.till(), totalSold, mortgageLoan, landPrice,
                landPrice + landBills(bank, townHall, company), premisesLostDay,
                landPrice + townHall.plots().stream().flatMap(p -> p.bills().stream())
                        .filter(b -> b.status() == Bill.Status.PAID).mapToLong(Bill::amountDue).sum(),
                boughtDay, firm, passbookTotal(bank, company, "company.entry.commission", "company.entry.licence",
                        "company.entry.new_sector"), passbookTotal(bank, company, "company.entry.grant_return"),
                bank.openBills(company).stream().mapToLong(Bill::amountDue).sum()
                        + suppliers.contracts().stream().filter(c -> c.buyer().equals(company))
                        .mapToLong(SupplyContract::owedSoFar).sum()
                        + staff.employees().stream().filter(e -> e.company().equals(company))
                        .mapToLong(Employee::accrued).sum());
    }

    /** Money that went out of the account for these concepts. */
    private static long passbookTotal(Bank bank, UUID company, String... keys) {
        var wanted = java.util.Set.of(keys);
        return bank.account(company).orElseThrow().passbook().stream()
                .filter(e -> e.amount() < 0 && wanted.contains(e.concept().key()))
                .mapToLong(e -> -e.amount()).sum();
    }

    /** Rent and land tax the bank paid to the town hall. */
    private static long landBills(Bank bank, TownHall townHall, UUID company) {
        return bank.bills().stream()
                .filter(b -> b.payer().equals(company) && b.payee().equals(townHall.source())
                        && b.status() == Bill.Status.PAID)
                .mapToLong(Bill::amountDue).sum();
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
