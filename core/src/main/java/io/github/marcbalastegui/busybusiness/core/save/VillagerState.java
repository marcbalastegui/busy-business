package io.github.marcbalastegui.busybusiness.core.save;

import java.util.Map;
import java.util.UUID;

/** A villager's economic life (purse, pantry, opinions, employer), to save and load. */
public record VillagerState(UUID id, String professionId, long purse, Map<String, Double> pantry,
                            Map<UUID, Double> opinions, int daysWithoutFood, UUID employer, boolean fullTime) {}
