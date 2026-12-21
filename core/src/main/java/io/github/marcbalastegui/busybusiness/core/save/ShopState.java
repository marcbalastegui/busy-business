package io.github.marcbalastegui.busybusiness.core.save;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Everything a {@link io.github.marcbalastegui.busybusiness.core.shop.Shop} needs to be rebuilt after the game
 * is saved and loaded. Plain data: the Minecraft layer turns it into NBT and back.
 */
public record ShopState(UUID id, String name, String sector, Set<String> sectors, int shopDay,
                        Map<String, Long> prices, long till, List<Batch> batches, boolean closedForHolidays,
                        boolean staffed, double reach, boolean premises) {
    /** Units of a good that arrived on the same shop day. */
    public record Batch(String goodId, int arrivalDay, int units) {}
}
