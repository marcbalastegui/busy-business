package io.github.marcbalastegui.busybusiness.core.cashbook;

import io.github.marcbalastegui.busybusiness.core.bank.Concept;
import io.github.marcbalastegui.busybusiness.core.bank.Notice;
import io.github.marcbalastegui.busybusiness.core.bank.PassbookEntry;
import io.github.marcbalastegui.busybusiness.core.shop.ShopDayLedger;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyNotice;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The company's cash book (DESIGN.md 4.9): one page per day, written at dusk, and a summary every 7 days.
 * Without an accountant a page only has the day's income and expenses; with one, it has everything.
 * It keeps the last {@link #MAX_PAGES} pages and every weekly summary. Everything is stored as data and
 * translation keys: the game shows it in Spanish, Catalan or English.
 */
public final class CashBook {
    /** Daily pages kept. PROVISIONAL. */
    public static final int MAX_PAGES = 28;
    /** Customer comments per shop and page. PROVISIONAL. */
    public static final int MAX_COMMENTS = 3;

    private static final Set<String> NOT_EXPENSES = Set.of("bank.entry.withdrawal");
    /** Most serious first, when two comments are equally repeated. */
    private static final List<ShopDayLedger.Reaction> SEVERITY = List.of(
            ShopDayLedger.Reaction.ABUSIVE_DEAL, ShopDayLedger.Reaction.WONT_COME_BACK,
            ShopDayLedger.Reaction.TOO_EXPENSIVE, ShopDayLedger.Reaction.FOUND_CLOSED, ShopDayLedger.Reaction.DEAR_DEAL,
            ShopDayLedger.Reaction.OUT_OF_STOCK, ShopDayLedger.Reaction.FAIR_DEAL);

    private final UUID company;
    private final int startDay;
    private boolean accountant;
    /**
     * The accountant left today (quit, fired or gone): tonight's page is still written in full, so the book says
     * why, and from tomorrow the pages are short. Mirrors hiring, where the page is full from that day.
     */
    private boolean leftToday;
    private final Deque<DayPage> pages = new ArrayDeque<>();
    private final List<WeekSummary> summaries = new ArrayList<>();
    private int pagesWritten;

    /** @param startDay the first day the book will have a page for */
    public CashBook(UUID company, int startDay) {
        this.company = company;
        this.startDay = startDay;
    }

    public UUID company() { return company; }
    public int startDay() { return startDay; }
    public boolean hasAccountant() { return accountant; }

    /** Turned on and off by the accountant (an employee). Turned off, today's page is still full. */
    public void setAccountant(boolean accountant) {
        leftToday = this.accountant && !accountant || leftToday && !accountant;
        this.accountant = accountant;
    }

    /** The pages kept, oldest first. */
    public List<DayPage> pages() { return List.copyOf(pages); }

    public List<WeekSummary> summaries() { return Collections.unmodifiableList(summaries); }

    /** Writes today's page at dusk, and the weekly summary if a week has just ended. */
    public DayPage writeDay(DayInputs in) {
        boolean full = accountant || leftToday;
        DayPage page = full ? detailedPage(in) : plainPage(in);
        pages.addLast(page);
        while (pages.size() > MAX_PAGES) pages.removeFirst();
        pagesWritten++;
        if (pagesWritten % 7 == 0) summaries.add(summarizeWeek(full));
        leftToday = false;
        return page;
    }

    // ---------------------------------------------------------------- pages

    private DayPage plainPage(DayInputs in) {
        return new DayPage(in.day(), false, income(in), expenses(in), List.of(), 0, 0, List.of(), List.of());
    }

    private DayPage detailedPage(DayInputs in) {
        List<ShopSection> sections = new ArrayList<>();
        for (DayInputs.ShopDay s : in.shops()) sections.add(section(s));
        return new DayPage(in.day(), true, income(in), expenses(in), otherMovements(in), in.tillCash(),
                in.bankBalance(), sections, notices(in));
    }

    private static long income(DayInputs in) {
        return in.shops().stream().mapToLong(s -> s.page().totalRevenue()).sum();
    }

    /** Money the bank charged today: each bill on its line, late fees on their own. */
    private static List<BookLine> expenses(DayInputs in) {
        List<BookLine> out = new ArrayList<>();
        for (PassbookEntry e : in.passbookToday()) {
            if (e.amount() < 0 && !NOT_EXPENSES.contains(e.concept().key())) {
                out.add(new BookLine(e.concept(), -e.amount()));
            }
        }
        return out;
    }

    /** Deposits, withdrawals and loans received: money that moved but was not earned or spent. */
    private static List<BookLine> otherMovements(DayInputs in) {
        List<BookLine> out = new ArrayList<>();
        for (PassbookEntry e : in.passbookToday()) {
            if (e.amount() > 0 || NOT_EXPENSES.contains(e.concept().key())) {
                out.add(new BookLine(e.concept(), e.amount()));
            }
        }
        return out;
    }

    private static ShopSection section(DayInputs.ShopDay s) {
        ShopDayLedger page = s.page();
        List<ShopSection.Sale> sales = new ArrayList<>();
        page.unitsSold().forEach((good, units) -> {
            long revenue = page.revenueByGood().getOrDefault(good, 0L);
            sales.add(new ShopSection.Sale(good, units, revenue, units == 0 ? 0 : Math.round(revenue / (double) units),
                    s.lonjaPrices().getOrDefault(good, 0L)));
        });
        List<ShopSection.Spoiled> spoiled = new ArrayList<>();
        page.spoiled().forEach((good, units) ->
                spoiled.add(new ShopSection.Spoiled(good, units, units * s.unitCosts().getOrDefault(good, 0L))));
        List<ShopSection.Unmet> unmet = new ArrayList<>();
        page.missed().forEach((good, reasons) ->
                reasons.forEach((reason, count) -> unmet.add(new ShopSection.Unmet(good, reason, count))));
        return new ShopSection(s.shop().name(), sales, s.received(), page.leftover(), spoiled, unmet,
                comments(page), s.reputation());
    }

    /** Groups today's reactions by what and about what, and keeps the most repeated. */
    static List<ShopSection.Comment> comments(ShopDayLedger page) {
        record Topic(ShopDayLedger.Reaction reaction, String goodId) {}
        Map<Topic, Integer> counts = new LinkedHashMap<>();
        Map<Topic, String> profession = new LinkedHashMap<>();
        page.reactions().forEach((key, n) -> {
            Topic t = new Topic(key.reaction(), key.goodId());
            counts.merge(t, n, Integer::sum);
            profession.merge(t, key.professionId(), (a, b) -> a.equals(b) ? a : "");
        });
        return counts.entrySet().stream()
                .sorted(Comparator.<Map.Entry<Topic, Integer>>comparingInt(Map.Entry::getValue).reversed()
                        .thenComparingInt(e -> SEVERITY.indexOf(e.getKey().reaction())))
                .limit(MAX_COMMENTS)
                .map(e -> new ShopSection.Comment(e.getKey().reaction(), e.getKey().goodId(),
                        profession.get(e.getKey()), e.getValue()))
                .toList();
    }

    /** Warnings worth reading: routine events (bills issued, deliveries) are left out. */
    private static List<Concept> notices(DayInputs in) {
        List<Concept> out = new ArrayList<>();
        for (Notice n : in.bankNotices()) {
            out.add(Concept.of("book.notice.bank." + n.kind().name().toLowerCase(java.util.Locale.ROOT),
                    Long.toString(n.amount())));
        }
        for (SupplyNotice n : in.supplyNotices()) {
            switch (n.kind()) {
                case SUSPENDED, RESUMED, RESCINDED_UNPAID, REGISTER_CLEARED, ENDED, MINIMUM_CHARGED, BREAKDOWN_AHEAD,
                     BREAKDOWN, BREAKDOWN_OVER, CHEAT_CAUGHT ->
                        out.add(Concept.of("book.notice.supply." + n.kind().name().toLowerCase(java.util.Locale.ROOT),
                                Long.toString(n.amount())));
                default -> { }
            }
        }
        out.addAll(in.otherNotices());
        for (var n : in.townNotices()) {
            switch (n.kind()) {
                case TAX_WARNING, REGISTERED, RECLAIMED, STALL_LOST, SEIZED_BY_BANK, STALL_LEFT, REGISTER_CLEARED ->
                        out.add(Concept.of("book.notice.land." + n.kind().name().toLowerCase(java.util.Locale.ROOT),
                                Long.toString(n.amount())));
                default -> { }
            }
        }
        for (var n : in.staffNotices()) {
            switch (n.kind()) {
                case ROBBED, QUIT_UNPAID, HIRED, FIRED, GONE, SHOP_CLOSED ->
                        out.add(Concept.of("book.notice.staff." + n.kind().name().toLowerCase(java.util.Locale.ROOT),
                                Long.toString(n.amount())));
                default -> { }
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- saving

    public io.github.marcbalastegui.busybusiness.core.save.CashBookState snapshot() {
        return new io.github.marcbalastegui.busybusiness.core.save.CashBookState(company, startDay, accountant,
                List.copyOf(pages), List.copyOf(summaries), pagesWritten, leftToday);
    }

    public static CashBook restore(io.github.marcbalastegui.busybusiness.core.save.CashBookState s) {
        CashBook book = new CashBook(s.company(), s.startDay());
        book.accountant = s.accountant();
        book.pages.addAll(s.pages());
        book.summaries.addAll(s.summaries());
        book.pagesWritten = s.pagesWritten();
        book.leftToday = s.leftToday();
        return book;
    }

    // ---------------------------------------------------------------- weekly summary

    private WeekSummary summarizeWeek(boolean full) {
        List<DayPage> week = new ArrayList<>(pages).subList(pages.size() - 7, pages.size());
        long income = week.stream().mapToLong(DayPage::income).sum();
        long expenses = week.stream().mapToLong(DayPage::totalExpenses).sum();
        Long previous = summaries.isEmpty() ? null : summaries.get(summaries.size() - 1).result();
        int number = summaries.size() + 1;
        int first = week.get(0).day();
        int last = week.get(week.size() - 1).day();
        if (!full) {
            return new WeekSummary(number, first, last, false, income, expenses, Map.of(), "", "", 0, 0, 0, 0,
                    previous);
        }
        Map<String, Integer> units = new LinkedHashMap<>();
        int spoiled = 0;
        int unmet = 0;
        Double repStart = null;
        double repEnd = 0;
        for (DayPage p : week) {
            if (!p.detailed()) continue;
            for (ShopSection s : p.shops()) {
                s.sales().forEach(sale -> units.merge(sale.goodId(), sale.units(), Integer::sum));
                spoiled += s.spoiled().stream().mapToInt(ShopSection.Spoiled::units).sum();
                unmet += s.unmet().stream().mapToInt(ShopSection.Unmet::customers).sum();
            }
            if (!p.shops().isEmpty()) {
                double rep = p.shops().stream().mapToDouble(ShopSection::reputation).average().orElse(0);
                if (repStart == null) repStart = rep;
                repEnd = rep;
            }
        }
        String best = units.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("");
        String worst = units.entrySet().stream().min(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("");
        return new WeekSummary(number, first, last, true, income, expenses, units, best, worst, spoiled, unmet,
                repStart == null ? 0 : repStart, repEnd, previous);
    }
}
