package io.github.marcbalastegui.busybusiness.core.econ;

import java.util.List;

/**
 * A villager profession: what it earns per day and what it needs.
 *
 * @param id          profession id (for example "minecraft:farmer")
 * @param dailyIncome average income per game day, in cents
 * @param needs       what this profession buys
 */
public record Profession(String id, long dailyIncome, List<Need> needs) {
    public Profession {
        needs = List.copyOf(needs);
    }
}
