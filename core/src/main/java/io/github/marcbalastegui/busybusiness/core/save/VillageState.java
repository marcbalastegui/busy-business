package io.github.marcbalastegui.busybusiness.core.save;

import java.util.List;
import java.util.Map;

/** A village economy without its shops (they are saved on their own), to save and load. */
public record VillageState(String name, int day, long treasury, long publicWorksSpent, long luxurySpent,
                           Map<String, Long> lonja, List<VillagerState> villagers) {}
