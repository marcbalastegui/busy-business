package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.bank.BankTuning;
import io.github.marcbalastegui.busybusiness.core.bank.Loan;
import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A bakery living through the bank, over weeks of simulated days. */
class BankScenarioTest {
    private final Catalog catalog = DefaultCatalog.create();
    private final Tuning tuning = Tuning.defaults();
    private final BankTuning bankTuning = BankTuning.defaults();

    @Test
    void fairBakeryPaysEverything() {
        var r = new BankScenario("fair").run(catalog, tuning, bankTuning);
        assertEquals(Loan.Status.REPAID, r.loan().status());
        assertFalse(r.seized());
        assertEquals(0, r.failedBills());
        r.weeks().forEach(w -> assertEquals(0, w.overdueBills(), "week " + w.week()));
    }

    @Test
    void bakeryThatBuysTooMuchEndsOnTheRegisterAndLosesCredit() {
        var r = new BankScenario("overstock").dailyDelivery(40).run(catalog, tuning, bankTuning);
        assertTrue(r.failedBills() > 0);
        assertFalse(r.canBorrowUnsecured(), "the bank should have heard from the farmer");
        var fair = new BankScenario("fair").run(catalog, tuning, bankTuning);
        assertTrue(fair.canBorrowUnsecured());
    }

    @Test
    void unreliableFarmersCostTheBakeryMoney() {
        // Buying what it sells (16 a day): a missed delivery means empty shelves. (Buying more than it sells,
        // a missed delivery can even help, because bread never goes bad yet.)
        var reliable = new BankScenario("reliable").dailyDelivery(16).farmerReliability(1.0)
                .run(catalog, tuning, bankTuning);
        var unreliable = new BankScenario("unreliable").dailyDelivery(16).farmerReliability(0.6)
                .run(catalog, tuning, bankTuning);
        assertTrue(unreliable.missedDeliveries() > 0);
        assertTrue(unreliable.finalBalance() < reliable.finalBalance());
    }

    @Test
    void abusingThePriceLeavesTheBakeryBrokeInTheLongRun() {
        var fair = new BankScenario("fair").days(120).run(catalog, tuning, bankTuning);
        var abuse = new BankScenario("abuse").priceFactor(2.5).days(120).run(catalog, tuning, bankTuning);
        assertTrue(abuse.finalBalance() < fair.finalBalance());
    }

    @Test
    void sameSeedSameBankResult() {
        var a = new BankScenario("a").seed(3).run(catalog, tuning, bankTuning);
        var b = new BankScenario("b").seed(3).run(catalog, tuning, bankTuning);
        assertEquals(a.weeks(), b.weeks());
    }
}
