package io.github.marcbalastegui.busybusiness.core.save;

import java.util.List;
import java.util.UUID;

/**
 * The town hall: the bills it collects besides land (licence fees, grants given back), every bill already put in
 * the treasury, who it put on the register, and its land. {@code plots} is null in saves from before the land came
 * into the game.
 */
public record TownHallState(List<UUID> otherBills, List<UUID> collectedBills, List<BankState.ListedState> listed,
                            List<PlotState> plots) {
    /** {@code holder} and {@code shop} null when there is none; {@code neighbour}: a villager's store has it. */
    public record PlotState(String id, String kind, int x1, int z1, int x2, int z2, UUID holder, long purchasePrice,
                            int heldSince, int leavingDay, int failedTaxBills, UUID shop, boolean neighbour, List<UUID> bills) {}
}
