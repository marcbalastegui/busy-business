package io.github.marcbalastegui.busybusiness.core.save;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The hospital of a village, to save and load: what it has in store, who is in its beds and who supplies it. */
public record HospitalState(boolean open, Map<String, Integer> stock, List<UUID> patients, List<ContractState> contracts) {
    public record ContractState(UUID shop, UUID player, String good, int perDay, long price, int lastDay, int misses) {}
}
