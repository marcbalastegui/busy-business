package io.github.marcbalastegui.busybusiness.core.cashbook;

import io.github.marcbalastegui.busybusiness.core.bank.Bank;
import io.github.marcbalastegui.busybusiness.core.bank.BankTuning;
import io.github.marcbalastegui.busybusiness.core.bank.Concept;
import io.github.marcbalastegui.busybusiness.core.bank.DefaulterRegistry;
import io.github.marcbalastegui.busybusiness.core.bank.Location;
import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.shop.ShopDayLedger;
import io.github.marcbalastegui.busybusiness.core.shop.ShopDayLedger.Reaction;
import io.github.marcbalastegui.busybusiness.core.sim.BankScenario;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The cash book (DESIGN.md 4.9). */
class CashBookTest {
    private static final String BREAD = "minecraft:bread";
    private final Catalog catalog = DefaultCatalog.create();
    private final Tuning tuning = Tuning.defaults();
    private final BankTuning bankTuning = BankTuning.defaults();

    private BankScenario.Result run(BankScenario s) {
        return s.run(catalog, tuning, bankTuning);
    }

    private static DayInputs emptyDay(int day) {
        return new DayInputs(day, List.of(), List.of(), 0, 0, List.of(), List.of(), List.of(), List.of(), List.of());
    }

    // ---- what a page has

    @Test
    void withoutAnAccountantAPageOnlyHasIncomeAndExpenses() {
        var book = run(new BankScenario("plain").accountant(false)).book();
        assertFalse(book.pages().isEmpty());
        for (DayPage p : book.pages()) {
            assertFalse(p.detailed());
            assertTrue(p.shops().isEmpty());
            assertTrue(p.notices().isEmpty());
            assertTrue(p.otherMovements().isEmpty());
        }
        assertTrue(book.pages().stream().anyMatch(p -> p.income() > 0));
        assertTrue(book.pages().stream().anyMatch(p -> p.totalExpenses() > 0));
    }

    @Test
    void withAnAccountantAPageHasSalesStockAndMoney() {
        var book = run(new BankScenario("detailed")).book();
        DayPage p = book.pages().get(book.pages().size() - 1);
        assertTrue(p.detailed());
        ShopSection s = p.shops().get(0);
        ShopSection.Sale bread = s.sales().stream().filter(x -> x.goodId().equals(BREAD)).findFirst().orElseThrow();
        assertEquals(p.income(), bread.revenue());
        assertTrue(bread.lonjaPrice() > 0);
        assertFalse(s.received().isEmpty());
        assertEquals(0, p.tillCash(), "the takings went to the bank");
        assertTrue(p.bankBalance() > 0);
        assertTrue(p.otherMovements().stream().anyMatch(l -> l.concept().key().equals("bank.entry.deposit")));
    }

    @Test
    void theBookAddsUpWithTheBank() {
        // Starting money (grant 20 + loan 30) + everything earned - everything spent = final balance.
        var r = run(new BankScenario("fair"));
        long income = 0, expenses = 0;
        int lastSummarized = 0;
        for (WeekSummary w : r.book().summaries()) {
            income += w.income();
            expenses += w.expenses();
            lastSummarized = w.lastDay();
        }
        for (DayPage p : r.book().pages()) {
            if (p.day() > lastSummarized) {
                income += p.income();
                expenses += p.totalExpenses();
            }
        }
        assertEquals(Money.emeralds(50) + income - expenses, r.finalBalance());
    }

    @Test
    void weeklySummaryIsTheSumOfItsDays() {
        var book = run(new BankScenario("fair")).book();
        WeekSummary last = book.summaries().get(book.summaries().size() - 1);
        long income = 0, expenses = 0;
        int sold = 0;
        for (DayPage p : book.pages()) {
            if (p.day() < last.firstDay() || p.day() > last.lastDay()) continue;
            income += p.income();
            expenses += p.totalExpenses();
            sold += p.shops().get(0).sales().stream().mapToInt(ShopSection.Sale::units).sum();
        }
        assertEquals(income, last.income());
        assertEquals(expenses, last.expenses());
        assertEquals(sold, last.unitsSold().get(BREAD));
        assertEquals(BREAD, last.bestSeller());
        assertTrue(last.previousResult() != null);
    }

    @Test
    void keepsTheLast28PagesAndEverySummary() {
        var book = run(new BankScenario("fair").days(60)).book();
        assertEquals(CashBook.MAX_PAGES, book.pages().size());
        assertEquals(33, book.pages().get(0).day());
        assertEquals(8, book.summaries().size());
    }

    @Test
    void anAccountantHiredMidweekWritesFullPagesFromThatDay() {
        CashBook book = new CashBook(UUID.randomUUID(), 1);
        for (int d = 1; d <= 3; d++) book.writeDay(emptyDay(d));
        book.setAccountant(true);
        for (int d = 4; d <= 7; d++) book.writeDay(emptyDay(d));
        assertFalse(book.pages().get(2).detailed());
        assertTrue(book.pages().get(3).detailed());
        assertTrue(book.summaries().get(0).detailed());
    }

    @Test
    void theDayTheAccountantLeavesThePageIsStillFull() {
        CashBook book = new CashBook(UUID.randomUUID(), 1);
        book.setAccountant(true);
        book.writeDay(emptyDay(1));
        book.setAccountant(false); // quits, is fired or is gone before tonight's page
        assertFalse(book.hasAccountant());
        assertTrue(book.writeDay(emptyDay(2)).detailed(), "tonight's page says why");
        assertFalse(book.writeDay(emptyDay(3)).detailed(), "from tomorrow the pages are short");

        book.setAccountant(true);
        book.writeDay(emptyDay(4));
        book.setAccountant(false);
        CashBook back = CashBook.restore(book.snapshot());
        assertTrue(back.writeDay(emptyDay(5)).detailed(), "a save in between does not lose it");
    }

    // ---- expenses and stock

    @Test
    void lateFeesGoOnTheirOwnLine() {
        var registry = new DefaulterRegistry(bankTuning.registerBlocksPerDay());
        Bank bank = new Bank(UUID.randomUUID(), "Bank", new Location(0, 0), bankTuning, registry);
        UUID company = UUID.randomUUID();
        bank.openAccount(company);
        bank.addBill(company, "townhall", Concept.of("bank.entry.rent"), Money.emeralds(10), 1);
        bank.startDay(1); // no money: late
        bank.deposit(company, 2, Money.emeralds(20));
        bank.startDay(2);
        var today = bank.account(company).orElseThrow().passbook().stream().filter(e -> e.day() == 2).toList();
        var inputs = new DayInputs(2, List.of(), today, 0, 0, List.of(), List.of(), List.of(), List.of(), List.of());
        DayPage page = new CashBook(company, 2).writeDay(inputs);
        assertEquals(2, page.expenses().size());
        assertEquals(Money.emeralds(10), page.expenses().get(0).amount());
        assertEquals("bank.entry.late_fee", page.expenses().get(1).concept().key());
        assertEquals(Money.emeralds(1), page.expenses().get(1).amount());
    }

    @Test
    void breadThatGoesBadIsWrittenDownWithItsValue() {
        var book = run(new BankScenario("overstock").dailyDelivery(28)).book();
        assertTrue(book.pages().stream()
                .flatMap(p -> p.shops().stream())
                .flatMap(s -> s.spoiled().stream())
                .anyMatch(x -> x.goodId().equals(BREAD) && x.units() > 0 && x.valueAtCost() > 0));
    }

    // ---- customer comments

    @Test
    void commentsAreGroupedAndOnlyTheMostRepeatedAreKept() {
        ShopDayLedger page = new ShopDayLedger();
        page.recordReaction(Reaction.TOO_EXPENSIVE, BREAD, "minecraft:farmer");
        page.recordReaction(Reaction.TOO_EXPENSIVE, BREAD, "minecraft:librarian");
        page.recordReaction(Reaction.TOO_EXPENSIVE, BREAD, "minecraft:farmer");
        page.recordReaction(Reaction.OUT_OF_STOCK, "minecraft:iron_hoe", "minecraft:farmer");
        page.recordReaction(Reaction.OUT_OF_STOCK, "minecraft:iron_hoe", "minecraft:farmer");
        page.recordReaction(Reaction.FAIR_DEAL, BREAD, "minecraft:nitwit");
        page.recordReaction(Reaction.FAIR_DEAL, BREAD, "minecraft:nitwit");
        page.recordReaction(Reaction.ABUSIVE_DEAL, BREAD, "minecraft:shepherd");

        var comments = CashBook.comments(page);
        assertEquals(CashBook.MAX_COMMENTS, comments.size());
        assertEquals(new ShopSection.Comment(Reaction.TOO_EXPENSIVE, BREAD, "", 3), comments.get(0));
        // Two tied at 2: the out-of-stock complaint comes before the praise.
        assertEquals(new ShopSection.Comment(Reaction.OUT_OF_STOCK, "minecraft:iron_hoe", "minecraft:farmer", 2),
                comments.get(1));
        assertEquals(Reaction.FAIR_DEAL, comments.get(2).reaction());
    }

    @Test
    void anAbusiveShopHearsComplaints() {
        var book = run(new BankScenario("abuse").priceFactor(2.5)).book();
        assertTrue(book.pages().stream()
                .flatMap(p -> p.shops().stream())
                .flatMap(s -> s.comments().stream())
                .anyMatch(c -> c.reaction() == Reaction.WONT_COME_BACK || c.reaction() == Reaction.ABUSIVE_DEAL
                        || c.reaction() == Reaction.TOO_EXPENSIVE));
    }

    @Test
    void aFairShopHearsPraise() {
        var book = run(new BankScenario("fair")).book();
        assertTrue(book.pages().stream()
                .flatMap(p -> p.shops().stream())
                .flatMap(s -> s.comments().stream())
                .anyMatch(c -> c.reaction() == Reaction.FAIR_DEAL));
    }

    @Test
    void savingAndRestoringKeepsPagesSummariesAndTheAccountant() {
        CashBook book = new CashBook(UUID.randomUUID(), 1);
        book.setAccountant(true);
        for (int d = 1; d <= 9; d++) book.writeDay(emptyDay(d));
        CashBook again = CashBook.restore(book.snapshot());
        assertEquals(book.pages(), again.pages());
        assertEquals(book.summaries(), again.summaries());
        assertTrue(again.hasAccountant());
        for (int d = 10; d <= 14; d++) {
            book.writeDay(emptyDay(d));
            again.writeDay(emptyDay(d));
        }
        assertEquals(book.summaries().size(), again.summaries().size(), "the week goes on counting");
    }
}
