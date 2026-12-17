package io.github.marcbalastegui.busybusiness.core.save;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A village's supply contracts, to save (DESIGN.md 4.8). Bills are saved with the bank and found by id.
 *
 * @param reliability        producers whose reliability was set by hand (the rest come from their id)
 * @param listedSettledSince buyer|producer pairs on the register, and the day they last owed nothing (or -1)
 * @param handledFailures    failed bills already acted on
 * @param overbilled         by contract, what a cheating producer charged for goods they kept (null in old worlds)
 * @param caughtCheats       producers caught cheating: they do not try it again
 */
public record SupplyState(List<ContractState> contracts, Map<String, Double> reliability,
                          Map<String, Integer> listedSettledSince, List<UUID> handledFailures,
                          Map<String, Long> overbilled, List<UUID> caughtCheats) {
    public record ContractState(UUID id, UUID buyer, UUID shop, UUID producer, String goodId, double dailyUnits,
                                double buildUp, int startDay, int endDay, String status, boolean noticeGiven,
                                long accruedValue, long accruedIndemnity, int delivered, double missed,
                                List<UUID> bills, List<UUID> paidToProducer,
                                double periodServed, double periodRefused) {}
}
