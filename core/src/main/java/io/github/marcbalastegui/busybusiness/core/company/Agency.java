package io.github.marcbalastegui.busybusiness.core.company;

import io.github.marcbalastegui.busybusiness.core.bank.Bank;
import io.github.marcbalastegui.busybusiness.core.bank.Bill;
import io.github.marcbalastegui.busybusiness.core.bank.Concept;
import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.land.Plot;
import io.github.marcbalastegui.busybusiness.core.land.TownHall;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.staff.Role;
import io.github.marcbalastegui.busybusiness.core.staff.Staff;
import io.github.marcbalastegui.busybusiness.core.supply.Suppliers;
import io.github.marcbalastegui.busybusiness.core.village.Diary;
import io.github.marcbalastegui.busybusiness.core.village.Village;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The village agency ("gestoría", DESIGN.md 3): registers companies and their licences, hands out the grant,
 * gives a letter of introduction for the bank, keeps the checklist, and handles papers for a commission.
 * A village without one uses its town hall instead: slower, dearer and with no letter.
 *
 * <p>Call {@link #morning(int)} once per game day, after {@link Bank#startDay(int)} and before
 * {@link TownHall#morning(int)} (so a licence bill paid today reaches the treasury today).
 */
public final class Agency {
    /** Who runs it. */
    public enum Kind { AGENCY, TOWN_HALL }

    private final Kind kind;
    private final UUID agent;
    private final Village village;
    private final Catalog catalog;
    private final Bank bank;
    private final TownHall townHall;
    private final Suppliers suppliers;
    private final Staff staff;
    private final CompanyRegistry registry;
    private final CompanyTuning tuning;
    private final List<Company> companies = new ArrayList<>();
    private final List<Paper> papers = new ArrayList<>();
    /** Papers the town hall has not done yet, in the order they came in. */
    private record Pending(Paper paper, Runnable run) {}
    private final List<Pending> pending = new ArrayList<>();
    private final List<AgencyNotice> notices = new ArrayList<>();

    /**
     * @param agent     the villager who works there and earns the commissions (ignored for the town hall, whose
     *                  commissions go to the treasury)
     * @param suppliers may be null if the village has no producers to sign with
     * @param staff     may be null if nobody can be hired yet
     */
    public Agency(Kind kind, UUID agent, Village village, Catalog catalog, Bank bank, TownHall townHall,
                  Suppliers suppliers, Staff staff, CompanyRegistry registry, CompanyTuning tuning) {
        this.kind = kind;
        this.agent = kind == Kind.AGENCY ? agent : null;
        if (kind == Kind.AGENCY && agent == null) throw new IllegalArgumentException("An agency needs its agent");
        this.village = village;
        this.catalog = catalog;
        this.bank = bank;
        this.townHall = townHall;
        this.suppliers = suppliers;
        this.staff = staff;
        this.registry = registry;
        this.tuning = tuning;
    }

    public Kind kind() { return kind; }
    public CompanyTuning tuning() { return tuning; }
    public List<Company> companies() { return Collections.unmodifiableList(companies); }
    public List<Paper> papers() { return Collections.unmodifiableList(papers); }

    /** The companies registered here, to save. */
    public List<io.github.marcbalastegui.busybusiness.core.save.CompanyState> snapshot() {
        List<io.github.marcbalastegui.busybusiness.core.save.CompanyState> out = new ArrayList<>();
        for (Company c : companies) {
            out.add(new io.github.marcbalastegui.busybusiness.core.save.CompanyState(c.id(), c.name(), c.owner(),
                    c.foundedDay(), c.hasLetter(), c.licences().values().stream()
                    .map(l -> new io.github.marcbalastegui.busybusiness.core.save.CompanyState.LicenceState(
                            l.sector(), l.sinceDay(), l.isSuspended(), l.bills().stream().map(Bill::id).toList()))
                    .toList(),
                    c.shops().stream().map(Shop::id).toList(), c.grant(), c.grantStatus().name(), c.grantDay(),
                    c.openDays(), c.grantReturn() == null ? null : c.grantReturn().id()));
        }
        return out;
    }

    /**
     * Puts back a saved company (the registry is restored apart). Its shops are found by id; one that no longer
     * exists is left out. Its bills are found in the bank: restore the bank first.
     */
    public Company restore(io.github.marcbalastegui.busybusiness.core.save.CompanyState s,
                           java.util.function.Function<UUID, Shop> shopById) {
        Company c = new Company(s.id(), s.name(), s.owner(), s.foundedDay(), s.hasLetter());
        for (var l : s.licences()) {
            Licence licence = new Licence(l.sector(), l.sinceDay());
            licence.setSuspended(l.suspended());
            l.bills().forEach(id -> bank.bill(id).ifPresent(licence::addBill));
            c.addLicence(licence);
        }
        if (s.grantReturn() != null) bank.bill(s.grantReturn()).ifPresent(c::setGrantReturn);
        c.setGrant(s.grant(), Company.GrantStatus.valueOf(s.grantStatus()));
        c.setGrantDay(s.grantDay());
        for (int i = 0; i < s.openDays(); i++) c.countOpenDay();
        companies.add(c);
        for (UUID id : s.shops()) {
            Shop shop = shopById.apply(id);
            if (shop != null) registerShop(c, shop);
        }
        return c;
    }

    /** The company a player owns here, if any. */
    public Optional<Company> companyOf(UUID owner) {
        return companies.stream().filter(c -> c.owner().equals(owner)).findFirst();
    }

    public Optional<Company> company(UUID id) {
        return companies.stream().filter(c -> c.id().equals(id)).findFirst();
    }

    // ---------------------------------------------------------------- registering

    /**
     * Registers a company with its first sector's licence (no fee to register). If the player has not had one in
     * this village yet, a grant comes out of the treasury (less if the treasury is short); it is paid into the
     * company's account once it has one. The agency gives a letter of introduction; the town hall does not, so the
     * bank lends the newcomer less for a few weeks.
     *
     * @throws IllegalArgumentException for a bad or taken name, an unknown sector, or a second company of the
     *                                  same player here
     */
    public Company register(UUID owner, String name, String sector, int today) {
        String clean = name == null ? "" : name.trim();
        if (clean.length() < tuning.minNameLength() || clean.length() > tuning.maxNameLength()) {
            throw new IllegalArgumentException("A company name has " + tuning.minNameLength() + " to "
                    + tuning.maxNameLength() + " letters");
        }
        if (registry.nameTaken(clean)) throw new IllegalArgumentException("That name is taken");
        if (registry.hasCompanyIn(owner, village.name())) {
            throw new IllegalArgumentException("This player already has a company in this village");
        }
        requireSector(sector);
        Company c = new Company(UUID.randomUUID(), clean, owner, today, kind == Kind.AGENCY);
        c.addLicence(new Licence(sector, today));
        registry.register(clean, owner, village.name());

        if (registry.hadGrantIn(owner, village.name())) {
            c.setGrant(0, Company.GrantStatus.NONE);
        } else {
            long amount = Math.min(tuning.grant(), village.treasury());
            village.takeFromTreasury(amount);
            registry.recordGrant(owner, village.name());
            c.setGrant(amount, amount > 0 ? Company.GrantStatus.AWAITING_ACCOUNT : Company.GrantStatus.NONE);
        }
        if (!c.hasLetter()) {
            bank.treatAsStranger(c.id(), today + tuning.strangerWeeks() * 7, tuning.strangerLimitFactor());
        }
        companies.add(c);
        notices.add(new AgencyNotice(today, AgencyNotice.Kind.REGISTERED, c.id(), clean, c.grant()));
        return c;
    }

    /**
     * Adds a sector: a one-off fee paid from the bank into the treasury, plus its weekly licence fee from then on.
     *
     * @throws IllegalArgumentException if it already has it, has no account or cannot pay
     */
    public void addSector(Company c, String sector, int today) {
        if (!sector.equals(io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.FISHERY)) requireSector(sector);
        if (c.licences().containsKey(sector)) throw new IllegalArgumentException("Already licensed");
        if (townHall.owes(c.id())) throw new IllegalArgumentException("The company owes the town hall money");
        if (bank.account(c.id()).isEmpty()) throw new IllegalArgumentException("The company has no bank account");
        if (!bank.pay(c.id(), today, Concept.of("company.entry.new_sector", sector), tuning.newSectorFee())) {
            throw new IllegalArgumentException("Not enough money in the bank");
        }
        village.addToTreasury(tuning.newSectorFee());
        c.addLicence(new Licence(sector, today));
        refreshShops(c);
        notices.add(new AgencyNotice(today, AgencyNotice.Kind.SECTOR_ADDED, c.id(), sector, tuning.newSectorFee()));
    }

    /** One of the company's shops: it sells what the company's licences in force cover. */
    public void registerShop(Company c, Shop shop) {
        c.addShop(shop);
        shop.setSectors(c.activeSectors());
    }

    // ---------------------------------------------------------------- papers

    /** Rent a free stall in the square for the company. */
    public Paper rentStall(Company c, int today) {
        return submit(c, Paper.Kind.STALL, today, () -> commission(tuning.stallCommission()), () -> 0L,
                () -> townHall.rentStall(c.id(), dayOf(c)).orElseThrow(
                        () -> new IllegalArgumentException("No free stall")));
    }

    /** Buy a plot for the company (the price is paid as at the town hall, the commission on top). */
    public Paper buyPlot(Company c, int xa, int za, int xb, int zb, int today) {
        Paper paper = submit(c, Paper.Kind.PLOT, today,
                () -> commission(Math.round(townHall.price(xa, za, xb, zb) * tuning.plotCommissionRate())),
                () -> townHall.price(xa, za, xb, zb),
                () -> townHall.buy(c.id(), xa, za, xb, zb, dayOf(c)), List.of(xa, za, xb, zb));
        return paper;
    }

    /** Rent a stall set up where the company wants it (in the game, around its counter). */
    public Paper rentStallAt(Company c, int xa, int za, int xb, int zb, int today) {
        return submit(c, Paper.Kind.STALL, today, () -> commission(tuning.stallCommission()), () -> 0L,
                () -> townHall.rentStallAt(c.id(), xa, za, xb, zb, dayOf(c)), List.of(xa, za, xb, zb));
    }

    /** Papers not done yet (only the town hall leaves them for later), to save. */
    public List<io.github.marcbalastegui.busybusiness.core.save.PendingPaperState> pendingSnapshot() {
        return pending.stream().map(p -> new io.github.marcbalastegui.busybusiness.core.save.PendingPaperState(
                p.paper().kind().name(), p.paper().company(), p.paper().submittedDay(), p.paper().args(),
                p.paper().textArgs())).toList();
    }

    /** Submits the saved papers again (restore the companies first). Hiring is not in the game yet. */
    public void restorePending(List<io.github.marcbalastegui.busybusiness.core.save.PendingPaperState> saved) {
        restorePending(saved, id -> null);
    }

    /** As above; contracts find their shop with {@code shopById}. */
    public void restorePending(List<io.github.marcbalastegui.busybusiness.core.save.PendingPaperState> saved,
                               java.util.function.Function<UUID, Shop> shopById) {
        for (var s : saved) {
            Optional<Company> c = company(s.company());
            if (c.isEmpty()) continue;
            List<Integer> a = s.args();
            switch (Paper.Kind.valueOf(s.kind())) {
                case PLOT -> buyPlot(c.get(), a.get(0), a.get(1), a.get(2), a.get(3), s.submittedDay());
                case STALL -> {
                    if (a.size() == 4) rentStallAt(c.get(), a.get(0), a.get(1), a.get(2), a.get(3), s.submittedDay());
                    else rentStall(c.get(), s.submittedDay());
                }
                case CONTRACT -> {
                    List<String> t = s.text();
                    if (t == null || t.size() < 3 || a.size() < 2) continue;
                    Shop shop = shopById.apply(UUID.fromString(t.get(0)));
                    if (shop != null) signContract(c.get(), shop, UUID.fromString(t.get(1)), t.get(2),
                            a.size() > 2 ? a.get(2) / 700.0 : a.get(1) / 100.0, a.get(0), s.submittedDay());
                }
                case HIRE -> {
                    List<String> t = s.text();
                    if (t == null || t.size() < 3 || a.isEmpty() || staff == null) continue;
                    Shop shop = t.get(2).isEmpty() ? null : shopById.apply(UUID.fromString(t.get(2)));
                    hire(c.get(), UUID.fromString(t.get(0)), Role.valueOf(t.get(1)), shop, a.get(0), s.submittedDay());
                }
                default -> { }
            }
        }
    }

    /** Sign a supply contract for one of the company's shops. */
    public Paper signContract(Company c, Shop shop, UUID producer, String goodId, double dailyUnits, int weeks,
                              int today) {
        if (suppliers == null) throw new IllegalStateException("No suppliers in this village");
        return submit(c, Paper.Kind.CONTRACT, today,
                () -> commission(Math.round(dailyUnits * 7 * suppliers.wholesalePrice(goodId)
                        * tuning.contractCommissionRate() * suppliers.commissionFactor(producer))),
                () -> 0L,
                () -> suppliers.sign(c.id(), shop, producer, goodId, dailyUnits, weeks, dayOf(c)),
                // Also by the week: 32 a week is not a round number a day, and one less would lose the discount.
                List.of(weeks, (int) Math.round(dailyUnits * 100), (int) Math.round(dailyUnits * 700)),
                List.of(shop.id().toString(), producer.toString(), goodId));
    }

    /** The village's producers, or null if it has none to sign with. */
    public Suppliers suppliers() { return suppliers; }

    /** Hire a villager for the company. */
    public Paper hire(Company c, UUID villagerId, Role role, Shop shop, long wage, int today) {
        if (staff == null) throw new IllegalStateException("Nobody can be hired here yet");
        return submit(c, Paper.Kind.HIRE, today, () -> commission(tuning.hireCommission()), () -> 0L,
                () -> staff.hire(c.id(), villagerId, role, shop, wage, dayOf(c)),
                List.of((int) wage), List.of(villagerId.toString(), role.name(), shop == null ? "" : shop.id().toString()));
    }

    /** The village's employees, or null if nobody can be hired here. */
    public Staff staff() { return staff; }

    /** The commission as this office charges it: the town hall's is dearer. */
    private long commission(long agencyCommission) {
        return kind == Kind.AGENCY ? agencyCommission : Math.round(agencyCommission * tuning.townHallCommission());
    }

    /** The day being processed: a paper the town hall finishes later is dated the day it gets done. */
    private int processingDay;

    private int dayOf(Company c) {
        return processingDay;
    }

    private Paper submit(Company c, Paper.Kind kind, int today, Supplier<Long> commission, Supplier<Long> upfront,
                         Supplier<Object> action) {
        return submit(c, kind, today, commission, upfront, action, List.of());
    }

    private Paper submit(Company c, Paper.Kind kind, int today, Supplier<Long> commission, Supplier<Long> upfront,
                         Supplier<Object> action, List<Integer> args) {
        return submit(c, kind, today, commission, upfront, action, args, List.of());
    }

    private Paper submit(Company c, Paper.Kind kind, int today, Supplier<Long> commission, Supplier<Long> upfront,
                         Supplier<Object> action, List<Integer> args, List<String> textArgs) {
        int delay = this.kind == Kind.AGENCY ? 0 : tuning.townHallDelayDays();
        Paper paper = new Paper(kind, c.id(), today, today + delay);
        paper.setArgs(args);
        paper.setTextArgs(textArgs);
        papers.add(paper);
        Runnable run = () -> run(c, paper, commission, upfront, action);
        if (delay == 0) {
            processingDay = today;
            run.run();
        } else {
            pending.add(new Pending(paper, run));
        }
        return paper;
    }

    private void run(Company c, Paper paper, Supplier<Long> commission, Supplier<Long> upfront,
                     Supplier<Object> action) {
        int day = processingDay;
        long fee = commission.get();
        var account = bank.account(c.id());
        if (account.isEmpty()) {
            paper.failed("The company has no bank account");
        } else if (account.get().balance() < fee + upfront.get()) {
            paper.failed("Not enough money in the bank");
        } else {
            try {
                Object result = action.get();
                bank.pay(c.id(), day, Concept.of("company.entry.commission", paper.kind().name()
                        .toLowerCase(java.util.Locale.ROOT)), fee);
                if (kind == Kind.AGENCY) village.payVillager(agent, fee,
                        Diary.Kind.FEE);
                else village.addToTreasury(fee);
                paper.done(result, fee);
            } catch (IllegalArgumentException e) {
                paper.failed(e.getMessage());
            }
        }
        notices.add(new AgencyNotice(day, paper.status() == Paper.Status.DONE ? AgencyNotice.Kind.PAPER_DONE
                : AgencyNotice.Kind.PAPER_FAILED, c.id(), paper.kind().name().toLowerCase(java.util.Locale.ROOT),
                paper.commission()));
    }

    // ---------------------------------------------------------------- the morning

    /**
     * Papers that are due get done; the grant is paid in (once there is an account), its condition is followed and
     * settled; licence fees are billed weekly through the town hall, and a licence whose fee failed is suspended
     * until the debt is paid. Returns what happened today (including papers done at once since yesterday).
     */
    public List<AgencyNotice> morning(int today) {
        processingDay = today;
        List<Pending> due = pending.stream().filter(p -> p.paper().dueDay() <= today).toList();
        pending.removeAll(due);
        for (Pending p : due) p.run().run();

        for (Company c : companies) {
            followGrant(c, today);
            followLicences(c, today);
        }
        List<AgencyNotice> out = new ArrayList<>(notices);
        notices.clear();
        return out;
    }

    /**
     * The company has just opened its account: the grant is paid in at once instead of at the next dawn. Does
     * nothing if the grant is not waiting for an account.
     */
    public void accountOpened(Company c, int today) {
        if (c.grantStatus() == Company.GrantStatus.AWAITING_ACCOUNT) followGrant(c, today);
    }

    private void followGrant(Company c, int today) {
        if (c.grantStatus() == Company.GrantStatus.AWAITING_ACCOUNT && bank.account(c.id()).isPresent()) {
            bank.receive(c.id(), today, Concept.of("company.entry.grant"), c.grant());
            c.setGrantStatus(Company.GrantStatus.RUNNING);
            c.setGrantDay(today);
            notices.add(new AgencyNotice(today, AgencyNotice.Kind.GRANT_PAID, c.id(), "", c.grant()));
            return;
        }
        if (c.grantStatus() != Company.GrantStatus.RUNNING) return;
        if (today > c.grantDay() && c.shops().stream().anyMatch(Shop::hasPremises)) c.countOpenDay();
        if (today - c.grantDay() >= tuning.grantDays()) {
            if (c.openDays() >= tuning.grantOpenDays()) {
                c.setGrantStatus(Company.GrantStatus.KEPT);
                notices.add(new AgencyNotice(today, AgencyNotice.Kind.GRANT_KEPT, c.id(), "", c.grant()));
            } else {
                c.setGrantStatus(Company.GrantStatus.TO_RETURN);
                c.setGrantReturn(townHall.billFor(c.id(), Concept.of("company.entry.grant_return"), c.grant(),
                        today + 1));
                notices.add(new AgencyNotice(today, AgencyNotice.Kind.GRANT_TO_RETURN, c.id(),
                        Integer.toString(c.openDays()), c.grant()));
            }
        }
    }

    private void followLicences(Company c, int today) {
        if (bank.account(c.id()).isEmpty()) return;
        boolean changed = false;
        for (Licence l : c.licences().values()) {
            boolean owes = l.bills().stream().anyMatch(b -> b.status() == Bill.Status.FAILED);
            if (owes && !l.isSuspended()) {
                l.setSuspended(true);
                changed = true;
                notices.add(new AgencyNotice(today, AgencyNotice.Kind.LICENCE_SUSPENDED, c.id(), l.sector(), 0));
            } else if (!owes && l.isSuspended()) {
                l.setSuspended(false);
                changed = true;
                notices.add(new AgencyNotice(today, AgencyNotice.Kind.LICENCE_RESTORED, c.id(), l.sector(), 0));
            }
            int held = today - l.sinceDay();
            if (held > 0 && held % tuning.billingDays() == 0) {
                l.addBill(townHall.billFor(c.id(), Concept.of("company.entry.licence", l.sector()),
                        tuning.licenceWeeklyFee(), today + 1));
                notices.add(new AgencyNotice(today, AgencyNotice.Kind.LICENCE_BILLED, c.id(), l.sector(),
                        tuning.licenceWeeklyFee()));
            }
        }
        if (changed) refreshShops(c);
    }

    private void refreshShops(Company c) {
        for (Shop s : c.shops()) s.setSectors(c.activeSectors());
    }

    private void requireSector(String sector) {
        boolean known = catalog.goods().stream().anyMatch(g -> g.sector().equals(sector));
        if (!known) throw new IllegalArgumentException("Unknown sector " + sector);
    }

    // ---------------------------------------------------------------- checklist

    /** The checklist, ticked from what the company has done so far (DESIGN.md 3). */
    public List<ChecklistStep> checklist(Company c) {
        boolean account = bank.account(c.id()).isPresent();
        boolean premises = !townHall.heldBy(c.id()).isEmpty();
        boolean placed = c.shops().stream().anyMatch(Shop::hasPremises)
                && townHall.heldBy(c.id()).stream().anyMatch(p -> p.shop() != null);
        boolean prices = c.shops().stream().anyMatch(Shop::hasPrices);
        boolean goods = (suppliers != null && suppliers.contracts().stream().anyMatch(k -> k.buyer().equals(c.id())))
                || c.shops().stream().anyMatch(s -> catalog.goods().stream().anyMatch(g -> s.stockOf(g.id()) > 0));
        boolean hired = staff != null && !staff.activeEmployees(c.id()).isEmpty();
        return List.of(
                new ChecklistStep(ChecklistStep.Step.REGISTERED, true, false),
                new ChecklistStep(ChecklistStep.Step.BANK_ACCOUNT, account, false),
                new ChecklistStep(ChecklistStep.Step.PREMISES, premises, false),
                new ChecklistStep(ChecklistStep.Step.SHOP_PLACED, placed, false),
                new ChecklistStep(ChecklistStep.Step.PRICES, prices, false),
                new ChecklistStep(ChecklistStep.Step.GOODS, goods, false),
                new ChecklistStep(ChecklistStep.Step.STAFF, hired, true));
    }

    /** For a plot or stall a paper produced: the town hall's object. */
    public static Optional<Plot> plotOf(Paper paper) {
        return paper.result() instanceof Plot p ? Optional.of(p) : Optional.empty();
    }
}
