package io.github.marcbalastegui.busybusiness.core.producer;

import java.util.List;

/**
 * Producer company knobs (DESIGN.md 5). ALL PLACEHOLDERS, to be balanced with the simulator.
 *
 * @param minWorkers         workers needed to found one
 * @param maxWorkers         more villagers than this with the trade add nothing
 * @param bigVillage         villagers a village needs to have producer companies
 * @param reliability        chance of delivering on a day without a breakdown
 * @param breakdownChance    chance, each day, that a breakdown is announced
 * @param breakdownNotice    days between the announcement and the breakdown
 * @param breakdownDays      days without deliveries
 * @param outsideInput       share of its full output a company can make with raw material from outside the village
 * @param discounts          volume discounts, by lots bought a week, lowest first
 * @param minWeeklyLots      least a contract buys a week, charged even if the buyer does not take it
 * @param commissionFactor   the agency's commission for these contracts is this many times the usual one
 * @param closeAfterEmptyDays days without a single worker until the company closes
 * @param foundingWait       days the town hall waits after a company opens before it founds another
 */
public record ProducerTuning(int minWorkers, int maxWorkers, int bigVillage, double reliability,
                             double breakdownChance, int breakdownNotice, int breakdownDays, double outsideInput,
                             List<Discount> discounts, int minWeeklyLots, double commissionFactor,
                             int closeAfterEmptyDays, int foundingWait) {
    public record Discount(int fromLots, double rate) {}

    public ProducerTuning {
        discounts = List.copyOf(discounts);
    }

    public static ProducerTuning defaults() {
        return new ProducerTuning(2, 4, 20, 0.99, 1 / 60.0, 3, 3, 0.3,
                List.of(new Discount(4, 0.05), new Discount(10, 0.10), new Discount(16, 0.15)), 2, 3, 7, 14);
    }

    /** The discount for buying this many lots a week. */
    public double discount(double weeklyLots) {
        double rate = 0;
        for (Discount d : discounts) if (weeklyLots >= d.fromLots() - 1e-6) rate = d.rate();
        return rate;
    }
}
