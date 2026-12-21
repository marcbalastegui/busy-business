package io.github.marcbalastegui.busybusiness.core.bank;

import io.github.marcbalastegui.busybusiness.core.econ.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The bank (DESIGN.md 4.5). */
class BankTest {
    private final BankTuning tuning = BankTuning.defaults();
    private final UUID company = new UUID(1, 1);
    private DefaulterRegistry registry;
    private Bank bank;

    @BeforeEach
    void setUp() {
        registry = new DefaulterRegistry(tuning.registerBlocksPerDay());
        bank = new Bank(new UUID(9, 9), "Bank", new Location(0, 0), tuning, registry);
        bank.openAccount(company);
    }

    private List<Notice> runDays(int from, int to) {
        List<Notice> all = new ArrayList<>();
        for (int d = from; d <= to; d++) all.addAll(bank.startDay(d));
        return all;
    }

    private long balance() {
        return bank.account(company).orElseThrow().balance();
    }

    // ---- account and passbook

    @Test
    void passbookAlwaysAddsUpToTheBalance() {
        bank.deposit(company, 1, Money.emeralds(20));
        bank.withdraw(company, 2, Money.emeralds(3));
        bank.addBill(company, "townhall", Concept.of("bank.entry.rent"), Money.emeralds(5), 3);
        bank.addBill(company, "townhall", Concept.of("bank.entry.rent"), Money.emeralds(50), 3);
        runDays(3, 12);
        Account a = bank.account(company).orElseThrow();
        assertTrue(a.isConsistent());
        assertEquals(Money.emeralds(12), a.balance());
    }

    @Test
    void cannotWithdrawMoreThanTheBalance() {
        bank.deposit(company, 1, Money.emeralds(5));
        assertFalse(bank.withdraw(company, 1, Money.emeralds(6)));
        assertEquals(Money.emeralds(5), balance());
    }

    // ---- bills

    @Test
    void billsAreChargedOldestFirst() {
        bank.deposit(company, 1, Money.emeralds(5));
        Bill newer = bank.addBill(company, "supplier", Concept.of("bank.entry.supplier"), Money.emeralds(5), 4);
        Bill older = bank.addBill(company, "townhall", Concept.of("bank.entry.rent"), Money.emeralds(5), 3);
        bank.startDay(4);
        assertEquals(Bill.Status.PAID, older.status());
        assertEquals(Bill.Status.OVERDUE, newer.status());
    }

    @Test
    void unpaidBillGetsALateFeeAndFailsAfterTheRetryDays() {
        Bill rent = bank.addBill(company, "townhall", Concept.of("bank.entry.rent"), Money.emeralds(10), 1);
        List<Notice> day1 = bank.startDay(1);
        assertEquals(Notice.Kind.BILL_LATE, day1.get(0).kind());
        assertEquals(Money.emeralds(1), rent.lateFee()); // 10 %
        List<Notice> later = runDays(2, 1 + tuning.billRetryDays());
        assertEquals(Bill.Status.FAILED, rent.status());
        assertTrue(later.stream().anyMatch(n -> n.kind() == Notice.Kind.BILL_FAILED));
    }

    @Test
    void smallBillsPayAtLeastTheMinimumLateFee() {
        Bill tiny = bank.addBill(company, "townhall", Concept.of("bank.entry.licence"), Money.emeralds(1), 1);
        bank.startDay(1);
        assertEquals(tuning.minLateFee(), tiny.lateFee());
    }

    @Test
    void overdueBillIsPaidWhenMoneyArrives() {
        Bill rent = bank.addBill(company, "townhall", Concept.of("bank.entry.rent"), Money.emeralds(10), 1);
        bank.startDay(1);
        bank.deposit(company, 2, Money.emeralds(20));
        bank.startDay(2);
        assertEquals(Bill.Status.PAID, rent.status());
        assertEquals(Money.emeralds(9), balance()); // 20 - 10 - 1 late fee
    }

    // ---- loans

    @Test
    void flatInterestIsSplitIntoEqualWeeklyInstallments() {
        Collateral land = new Collateral("plot-1", Money.emeralds(1000));
        Loan loan = bank.takeLoan(company, Money.emeralds(100), 10, 16, land, 0);
        assertEquals(Money.emeralds(110), loan.totalToRepay()); // 10 % flat
        assertEquals(10, loan.installments().size());
        assertEquals(Money.emeralds(110), loan.installments().stream().mapToLong(Bill::amount).sum());
        loan.installments().forEach(b -> assertEquals(Money.emeralds(11), b.amount()));
        assertEquals(7, loan.installments().get(0).dueDay());
        assertEquals(Money.emeralds(100), balance());
    }

    @Test
    void roundingRemainderGoesToTheLastInstallment() {
        Loan loan = bank.takeLoan(company, 1001, 3, 16, null, 0); // 10.01 emeralds at 25 %
        assertEquals(loan.totalToRepay(), loan.installments().stream().mapToLong(Bill::amount).sum());
    }

    @Test
    void unsecuredLimitDependsOnTheVillageSize() {
        LoanOffer offer = bank.offer(company, 16, null, 0).orElseThrow();
        assertEquals(Money.emeralds(32), offer.maxAmount());
        assertEquals(tuning.unsecuredRate(), offer.rate(), 1e-9);
        assertThrows(IllegalArgumentException.class,
                () -> bank.takeLoan(company, Money.emeralds(33), 4, 16, null, 0));
        assertThrows(IllegalArgumentException.class,
                () -> bank.takeLoan(company, Money.emeralds(10), tuning.unsecuredMaxWeeks() + 1, 16, null, 0));
    }

    @Test
    void outstandingUnsecuredDebtReducesTheNextOffer() {
        bank.takeLoan(company, Money.emeralds(20), 4, 16, null, 0);
        assertEquals(Money.emeralds(12), bank.offer(company, 16, null, 0).orElseThrow().maxAmount());
    }

    @Test
    void mortgageIsBiggerAndCheaperAndCollateralCannotBePledgedTwice() {
        Collateral land = new Collateral("plot-1", Money.emeralds(100));
        LoanOffer mortgage = bank.offer(company, 16, land, 0).orElseThrow();
        assertEquals(Money.emeralds(60), mortgage.maxAmount());
        assertTrue(mortgage.rate() < bank.offer(company, 16, null, 0).orElseThrow().rate());
        bank.takeLoan(company, Money.emeralds(60), 20, 16, land, 0);
        assertTrue(bank.offer(company, 16, land, 0).isEmpty());
    }

    @Test
    void installmentsArePaidAndTheLoanEnds() {
        bank.deposit(company, 0, Money.emeralds(20)); // enough to pay the interest too
        Loan loan = bank.takeLoan(company, Money.emeralds(20), 4, 16, null, 0);
        List<Notice> notices = runDays(1, 28);
        assertEquals(Loan.Status.REPAID, loan.status());
        assertTrue(notices.stream().anyMatch(n -> n.kind() == Notice.Kind.LOAN_REPAID));
        assertEquals(Money.emeralds(20) - loan.totalToRepay() + Money.emeralds(20), balance());
    }

    @Test
    void unpaidInstallmentsGoThroughTheThreeSteps() {
        Loan loan = bank.takeLoan(company, Money.emeralds(30), 8, 16, null, 0);
        bank.withdraw(company, 0, Money.emeralds(30)); // spent it all

        List<Notice> week1 = runDays(1, 7);
        assertTrue(week1.stream().anyMatch(n -> n.kind() == Notice.Kind.INSTALLMENT_LATE));
        assertEquals(CreditRating.NORMAL, bank.rating(company, 7));

        List<Notice> week2 = runDays(8, 14);
        assertTrue(week2.stream().anyMatch(n -> n.kind() == Notice.Kind.DOWNGRADED_AND_REGISTERED));
        assertTrue(registry.isListedBy(company, bank.registrySource()));
        assertEquals(CreditRating.DEFAULTER, bank.rating(company, 15)); // the news needs a day even here

        List<Notice> week3 = runDays(15, 21);
        assertTrue(week3.stream().anyMatch(n -> n.kind() == Notice.Kind.SEIZURE));
        assertEquals(Loan.Status.SEIZED, loan.status());
        assertTrue(loan.installments().stream().noneMatch(Bill::isOpen));
    }

    @Test
    void payingTheArrearsStopsTheSteps() {
        Loan loan = bank.takeLoan(company, Money.emeralds(30), 8, 16, null, 0);
        bank.withdraw(company, 0, Money.emeralds(30));
        runDays(1, 7); // one installment late
        bank.deposit(company, 8, Money.emeralds(40));
        runDays(8, 30);
        assertEquals(Loan.Status.ACTIVE, loan.status());
        assertEquals(0, loan.overdueInstallments());
        assertFalse(registry.isListedBy(company, bank.registrySource()));
    }

    @Test
    void earlyRepaymentCostsLessThanTheRemainingInstallments() {
        bank.deposit(company, 0, Money.emeralds(20));
        Loan loan = bank.takeLoan(company, Money.emeralds(30), 8, 16, null, 0);
        runDays(1, 14); // two installments paid
        long remaining = loan.installments().stream().filter(Bill::isOpen).mapToLong(Bill::amount).sum();
        long cost = bank.earlyRepaymentCost(loan, 14);
        assertTrue(cost < remaining, "cost " + cost + " vs remaining " + remaining);
        assertTrue(cost > loan.outstandingPrincipal());
        assertTrue(bank.repayEarly(loan, 14));
        assertEquals(Loan.Status.REPAID, loan.status());
        assertTrue(bank.account(company).orElseThrow().isConsistent());
    }

    // ---- history and register

    @Test
    void paymentsOnTimeImproveTheRatingAndTheLimit() {
        bank.deposit(company, 0, Money.emeralds(100));
        bank.takeLoan(company, Money.emeralds(30), tuning.goodStreak(), 16, null, 0);
        runDays(1, 7 * tuning.goodStreak());
        int day = 7 * tuning.goodStreak();
        assertEquals(CreditRating.GOOD, bank.rating(company, day));
        assertEquals(Math.round(Money.emeralds(32) * tuning.goodLimitFactor()),
                bank.offer(company, 16, null, day).orElseThrow().maxAmount());
    }

    @Test
    void knownDefaulterGetsNoUnsecuredLoanButCanMortgage() {
        registry.list(company, "supplier:miller", new Location(0, 0), 0);
        assertTrue(bank.offer(company, 16, null, 1).isEmpty());
        LoanOffer mortgage = bank.offer(company, 16, new Collateral("plot", Money.emeralds(100)), 1).orElseThrow();
        assertEquals(tuning.securedRate() + tuning.defaulterRateDelta(), mortgage.rate(), 1e-9);
    }

    @Test
    void newsOfTheRegisterReachesNearBanksBeforeFarOnes() {
        Bank near = new Bank(UUID.randomUUID(), "Near", new Location(300, 0), tuning, registry);
        Bank far = new Bank(UUID.randomUUID(), "Far", new Location(3000, 0), tuning, registry);
        registry.list(company, "bank:origin", new Location(0, 0), 10);
        assertEquals(CreditRating.NORMAL, near.rating(company, 10));
        assertEquals(CreditRating.DEFAULTER, near.rating(company, 11));
        assertEquals(CreditRating.NORMAL, far.rating(company, 19));
        assertEquals(CreditRating.DEFAULTER, far.rating(company, 20));
    }

    @Test
    void clientLeavesTheRegisterDaysAfterPayingEverything() {
        bank.takeLoan(company, Money.emeralds(30), 8, 16, null, 0);
        bank.withdraw(company, 0, Money.emeralds(30));
        runDays(1, 14); // two late: registered on day 14
        assertTrue(registry.isListedBy(company, bank.registrySource()));
        bank.deposit(company, 15, Money.emeralds(100));
        List<Notice> notices = runDays(15, 15 + tuning.registerClearDays());
        assertTrue(notices.stream().anyMatch(n -> n.kind() == Notice.Kind.REGISTER_CLEARED));
        assertFalse(registry.isListedBy(company, bank.registrySource()));
    }
}
