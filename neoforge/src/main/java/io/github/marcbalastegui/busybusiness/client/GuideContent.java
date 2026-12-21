package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.bank.BankTuning;
import io.github.marcbalastegui.busybusiness.core.company.CompanyTuning;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.land.LandTuning;
import io.github.marcbalastegui.busybusiness.core.staff.StaffTuning;
import io.github.marcbalastegui.busybusiness.core.producer.ProducerTuning;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyTuning;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * What the guide book says (DESIGN.md 5): its chapters, in the order the game is played, and the concepts in each.
 * The texts are in the language files ({@code busybusiness.guide.<chapter>.<term>.title} and {@code .text}); the
 * figures come from the mod's settings when the book is opened, so a changed figure never leaves the guide behind.
 */
final class GuideContent {
    private GuideContent() {}

    record Chapter(String id, ItemStack icon, List<String> terms) {
        Component title() { return Component.translatable("busybusiness.guide." + id + ".title"); }
    }

    static Component termTitle(String chapter, String term) {
        return Component.translatable("busybusiness.guide." + chapter + "." + term + ".title");
    }

    static Component termText(String chapter, String term) {
        Supplier<Object[]> args = ARGS.get(chapter + "." + term);
        return Component.translatable("busybusiness.guide." + chapter + "." + term + ".text",
                args == null ? new Object[0] : args.get());
    }

    static final List<Chapter> CHAPTERS = List.of(
            chapter("start", ModContent.INTRODUCTION_LETTER.get(), "registry", "sector", "licence", "grant",
                    "commission", "letter", "steps", "town_hall"),
            chapter("bank", ModContent.BANKBOOK.get(), "account", "bankbook", "deposit", "debit", "late_fee", "loan",
                    "installment", "mortgage", "rating", "defaulters", "seizure"),
            chapter("shop", ModContent.COUNTER.get(), "counter", "storeroom", "expiry", "till", "board", "lonja",
                    "fair_price", "reputation", "customers", "presence"),
            chapter("supply", ModContent.SUPPLY_CONTRACT.get(), "contract", "delivery", "full_storeroom",
                    "reliability", "notice", "default", "company", "volume", "breakdown"),
            chapter("land", ModContent.BOUNDARY_STONE.get(), "stall", "plot", "zones", "stones", "tax", "treasury",
                    "default"),
            chapter("staff", Items.NAME_TAG, "hiring", "assistant", "collector", "accountant", "wages"),
            chapter("book", ModContent.CASH_BOOK.get(), "day", "accountant", "week"),
            chapter("lens", ModContent.MAGNIFIER.get(), "magnifier", "link", "overview", "diary"));

    private static Chapter chapter(String id, ItemLike icon, String... terms) {
        return new Chapter(id, new ItemStack(icon), List.of(terms));
    }

    private static final CompanyTuning C = CompanyTuning.defaults();
    private static final BankTuning B = BankTuning.defaults();
    private static final LandTuning L = LandTuning.defaults();
    private static final StaffTuning S = StaffTuning.defaults();
    private static final SupplyTuning P = SupplyTuning.defaults();
    private static final ProducerTuning Q = ProducerTuning.defaults();
    private static final Tuning T = Tuning.defaults();

    private static String m(long cents) { return Money.format(cents); }

    private static String pct(double share) { return Long.toString(Math.round(share * 100)); }

    private static String x(double factor) { return "x" + String.valueOf(factor).replaceAll("\\.0$", ""); }

    /** The figures each text uses, in the order of its %s. */
    private static final Map<String, Supplier<Object[]>> ARGS = Map.ofEntries(
            Map.entry("start.registry", () -> new Object[]{C.minNameLength(), C.maxNameLength()}),
            Map.entry("start.sector", () -> new Object[]{m(C.newSectorFee())}),
            Map.entry("start.licence", () -> new Object[]{m(C.licenceWeeklyFee())}),
            Map.entry("start.grant", () -> new Object[]{m(C.grant()), C.grantOpenDays(), C.grantDays()}),
            Map.entry("start.commission", () -> new Object[]{m(C.stallCommission()), pct(C.plotCommissionRate()),
                    pct(C.contractCommissionRate()), m(C.hireCommission())}),
            Map.entry("start.letter", () -> new Object[]{pct(C.strangerLimitFactor()), C.strangerWeeks()}),
            Map.entry("start.town_hall", () -> new Object[]{C.townHallDelayDays(),
                    pct(C.townHallCommission() - 1)}),
            Map.entry("bank.bankbook", () -> new Object[]{
                    m(io.github.marcbalastegui.busybusiness.world.BankService.NEW_BANKBOOK_FEE)}),
            Map.entry("bank.late_fee", () -> new Object[]{pct(B.lateFeeRate()), m(B.minLateFee()),
                    B.billRetryDays()}),
            Map.entry("bank.loan", () -> new Object[]{m(B.unsecuredPerVillager()), pct(B.unsecuredRate()),
                    B.unsecuredMaxWeeks()}),
            Map.entry("bank.mortgage", () -> new Object[]{pct(B.securedLoanToValue()), pct(B.securedRate()),
                    B.securedMaxWeeks()}),
            Map.entry("bank.rating", () -> new Object[]{B.goodStreak()}),
            Map.entry("bank.defaulters", () -> new Object[]{B.registerBlocksPerDay(), B.registerClearDays()}),
            Map.entry("bank.seizure", () -> new Object[]{B.warnAt(), B.downgradeAt(), B.seizeAt()}),
            Map.entry("shop.expiry", () -> new Object[]{
                    BusyBusiness.CATALOG.good("minecraft:bread").shelfLifeDays()}),
            Map.entry("shop.fair_price", () -> new Object[]{x(T.fairPriceRatio()), x(T.dearPriceRatio())}),
            Map.entry("supply.reliability", () -> new Object[]{pct(P.minReliability()), pct(P.maxReliability()),
                    pct(P.indemnityRate())}),
            Map.entry("supply.notice", () -> new Object[]{P.noticeDays()}),
            Map.entry("supply.default", () -> new Object[]{P.registerClearDays()}),
            Map.entry("supply.company", () -> new Object[]{pct(C.contractCommissionRate() * Q.commissionFactor())}),
            Map.entry("supply.volume", () -> new Object[]{pct(Q.discounts().getLast().rate())}),
            Map.entry("supply.breakdown", () -> new Object[]{Q.breakdownNotice(), Q.breakdownDays()}),
            Map.entry("land.stall", () -> new Object[]{m(L.stallRent())}),
            Map.entry("land.plot", () -> new Object[]{L.minSide(), L.maxSide()}),
            Map.entry("land.zones", () -> new Object[]{L.centreRadius(), m(L.centrePrice()), L.quarterRadius(),
                    m(L.quarterPrice()), pct(L.quarterReach()), m(L.outskirtsPrice()), pct(L.outskirtsReach())}),
            Map.entry("land.tax", () -> new Object[]{pct(L.weeklyTaxRate())}),
            Map.entry("staff.hiring", () -> new Object[]{m(C.hireCommission())}),
            Map.entry("staff.assistant", () -> new Object[]{m(S.assistantWage())}),
            Map.entry("staff.collector", () -> new Object[]{m(S.collectorWagePerTrip()), S.collectorInterval(),
                    S.maxCollectorInterval(), S.safeBlocks(), pct(S.maxRobbery())}),
            Map.entry("staff.accountant", () -> new Object[]{m(S.accountantWage())}),
            Map.entry("lens.magnifier", () -> new Object[]{
                    io.github.marcbalastegui.busybusiness.world.Kiosk.MAGNIFIER_PRICE}),
            Map.entry("lens.overview", () -> new Object[]{MagnifierKey.KEY.getTranslatedKeyMessage()}),
            Map.entry("staff.wages", () -> new Object[]{S.billingDays()}));
}
